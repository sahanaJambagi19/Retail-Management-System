package com.retailmanagement.service;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.SaleDto;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.*;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.exception.InsufficientStockException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.AuthUser;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.Money;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * POS checkout. The whole checkout is ONE database transaction: stock locks, price calculation, invoice number,
 * sale + items + payments, stock reduction, stock movements, coupon usage and loyalty points commit together or not at all.
 * Prices, discounts and taxes are always computed here on the server; the client only sends product ids, quantities and payments.
 */
@Service
@RequiredArgsConstructor
public class SaleService {
    private final ProductRepository products;
    private final CustomerRepository customers;
    private final SaleRepository sales;
    private final CouponRepository coupons;
    private final CouponUsageRepository couponUsages;
    private final DiscountRepository discounts;
    private final PaymentAllocationRepository allocations;
    private final InventoryRepository inventory;
    private final UserRepository users;
    private final StockService stock;
    private final CouponService couponService;
    private final InvoiceNumberService invoiceNumbers;
    private final SettingService settings;
    private final BranchResolver branchResolver;
    private final AuditService audit;
    private final NotificationService notifications;

    private static final class Line {
        Product product; Inventory inv; int qty, available;
        BigDecimal unit, gross, campaign, net, alloc = Money.ZERO, discount, taxable, tax, total;
    }

    private static final class Pricing {
        List<Line> lines = new ArrayList<>(); Customer customer; Coupon coupon;
        BigDecimal subtotal = Money.ZERO, discountTotal = Money.ZERO, taxTotal = Money.ZERO, grand = Money.ZERO;
        BigDecimal custDisc = Money.ZERO, manual = Money.ZERO, couponDisc = Money.ZERO, pointsDisc = Money.ZERO;
        int pointsUsed, pointsToEarn;
    }

    private BigDecimal campaignDiscount(Product p, int qty, BigDecimal gross, LocalDateTime now) {
        BigDecimal best = Money.ZERO;
        for (Discount d : discounts.findActiveFor(now, p.getId(), p.getCategory().getId())) {
            BigDecimal v = d.getDiscountType() == DiscountType.PERCENTAGE ? Money.pct(gross, d.getDiscountValue())
                    : Money.round(d.getDiscountValue().multiply(BigDecimal.valueOf(qty)));
            if (v.compareTo(best) > 0) best = v;
        }
        return best.min(gross);
    }

    /** Shared by quote (lock=false) and checkout (lock=true). */
    private Pricing price(SaleDto.CheckoutRequest req, AuthUser au, Branch branch, boolean lock) {
        if (req.items() == null || req.items().isEmpty()) throw ApiException.badRequest("EMPTY_CART", "The cart is empty");
        Pricing pr = new Pricing();
        LocalDateTime now = LocalDateTime.now();
        // 1. customer first (lock order everywhere: customer -> inventory rows by product id -> coupon -> invoice sequence)
        if (req.customerId() != null) {
            pr.customer = (lock ? customers.lockById(req.customerId()) : customers.findById(req.customerId()))
                    .orElseThrow(() -> ApiException.badRequest("INVALID_CUSTOMER", "Customer not found"));
            if (!pr.customer.isActive()) throw ApiException.badRequest("CUSTOMER_INACTIVE", "Customer account is inactive");
        }
        // 2. merge duplicate lines; TreeMap => ascending product id => deterministic lock order (no deadlocks between carts)
        TreeMap<Long, Integer> qtyByProduct = new TreeMap<>();
        for (SaleDto.CheckoutItem it : req.items()) {
            if (it.quantity() == null || it.quantity() <= 0) throw ApiException.badRequest("INVALID_QUANTITY", "Quantity must be positive");
            qtyByProduct.merge(it.productId(), it.quantity(), Integer::sum);
        }
        BigDecimal base = Money.ZERO;
        for (var e : qtyByProduct.entrySet()) {
            Product p = products.findById(e.getKey()).orElseThrow(() -> ApiException.badRequest("INVALID_PRODUCT", "Product " + e.getKey() + " not found"));
            if (p.getStatus() != EntityStatus.ACTIVE) throw ApiException.badRequest("PRODUCT_INACTIVE", "'" + p.getName() + "' is not available for sale");
            if (p.getExpiryDate() != null && p.getExpiryDate().isBefore(LocalDate.now())) throw ApiException.badRequest("PRODUCT_EXPIRED", "'" + p.getName() + "' has expired and cannot be sold");
            Line l = new Line();
            l.product = p; l.qty = e.getValue();
            if (lock) {
                l.inv = stock.lock(p.getId(), branch.getId());
                l.available = l.inv.getQuantity();
                if (l.available < l.qty) throw new InsufficientStockException(p.getName(), l.available, l.qty);
            } else {
                l.available = inventory.findByProductIdAndBranchId(p.getId(), branch.getId()).map(Inventory::getQuantity).orElse(0);
            }
            l.unit = p.getSellingPrice();
            l.gross = Money.round(l.unit.multiply(BigDecimal.valueOf(l.qty)));
            l.campaign = campaignDiscount(p, l.qty, l.gross, now);
            l.net = l.gross.subtract(l.campaign);
            base = base.add(l.net);
            pr.lines.add(l);
        }
        // 3. order-level discounts applied sequentially on the running amount
        BigDecimal running = base;
        if (pr.customer != null && pr.customer.getDiscountPercent().signum() > 0) {
            pr.custDisc = Money.pct(running, pr.customer.getDiscountPercent()); running = running.subtract(pr.custDisc);
        }
        if (req.manualDiscountPercent() != null && req.manualDiscountPercent().signum() > 0) {
            BigDecimal limit = au.isManagement() ? BigDecimal.valueOf(100) : settings.getDecimal("cashier.max_discount_percent", "10");
            if (req.manualDiscountPercent().compareTo(limit) > 0)
                throw ApiException.forbidden("DISCOUNT_NOT_AUTHORIZED", "You can apply at most " + limit.stripTrailingZeros().toPlainString() + "% manual discount");
            pr.manual = Money.pct(running, req.manualDiscountPercent()); running = running.subtract(pr.manual);
        }
        if (req.couponCode() != null && !req.couponCode().isBlank()) {
            String code = req.couponCode().trim();
            Coupon c = (lock ? coupons.lockByCode(code) : coupons.findByCodeIgnoreCase(code))
                    .orElseThrow(() -> ApiException.badRequest("INVALID_COUPON", "Coupon not found"));
            couponService.validate(c, base, pr.customer, now);   // minimum purchase is checked against the post-campaign cart value
            pr.coupon = c; pr.couponDisc = couponService.compute(c, running); running = running.subtract(pr.couponDisc);
        }
        int redeem = req.redeemPoints() == null ? 0 : req.redeemPoints();
        if (redeem > 0) {
            if (pr.customer == null) throw ApiException.badRequest("POINTS_NEED_CUSTOMER", "Select a customer to redeem loyalty points");
            if (redeem > pr.customer.getLoyaltyPoints()) throw ApiException.badRequest("INSUFFICIENT_POINTS", "Customer only has " + pr.customer.getLoyaltyPoints() + " points");
            BigDecimal pv = settings.getDecimal("loyalty.point_value", "1");
            if (pv.signum() <= 0) throw ApiException.badRequest("POINTS_DISABLED", "Point redemption is disabled");
            int useful = running.divide(pv, 0, RoundingMode.CEILING).intValue();
            pr.pointsUsed = Math.min(redeem, useful);
            pr.pointsDisc = Money.round(pv.multiply(BigDecimal.valueOf(pr.pointsUsed))).min(running);
            running = running.subtract(pr.pointsDisc);
        }
        // 4. spread the order-level discount across lines proportionally (last line takes the rounding remainder)
        BigDecimal orderDisc = pr.custDisc.add(pr.manual).add(pr.couponDisc).add(pr.pointsDisc);
        BigDecimal remaining = orderDisc;
        for (int i = 0; i < pr.lines.size(); i++) {
            Line l = pr.lines.get(i);
            BigDecimal a = i == pr.lines.size() - 1 ? remaining
                    : base.signum() == 0 ? Money.ZERO : Money.round(orderDisc.multiply(l.net).divide(base, 6, RoundingMode.HALF_UP));
            a = a.min(remaining).min(l.net);
            l.alloc = a; remaining = remaining.subtract(a);
            l.discount = l.campaign.add(l.alloc);
            l.taxable = l.gross.subtract(l.discount);
            l.tax = Money.pct(l.taxable, l.product.getTaxPercent());
            l.total = l.taxable.add(l.tax);
            pr.subtotal = pr.subtotal.add(l.gross); pr.discountTotal = pr.discountTotal.add(l.discount);
            pr.taxTotal = pr.taxTotal.add(l.tax); pr.grand = pr.grand.add(l.total);
        }
        int per100 = settings.getDecimal("loyalty.points_per_100_spent", "1").intValue();
        pr.pointsToEarn = pr.customer == null ? 0 : pr.grand.divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN).intValue() * per100;
        return pr;
    }

    /** Server-side price preview for the POS screen (no locks, no writes). */
    @Transactional(readOnly = true)
    public SaleDto.Quote quote(SaleDto.CheckoutRequest req) {
        AuthUser au = SecurityUtil.current();
        Pricing pr = price(req, au, branchResolver.resolve(au), false);
        return new SaleDto.Quote(pr.lines.stream().map(l -> new SaleDto.QuoteLine(l.product.getId(), l.product.getName(), l.product.getSku(), l.qty, l.unit,
                l.discount, l.product.getTaxPercent(), l.tax, l.total, l.available)).toList(),
                pr.subtotal, pr.discountTotal, pr.taxTotal, pr.grand, pr.custDisc, pr.manual, pr.couponDisc, pr.pointsDisc, pr.pointsUsed, pr.pointsToEarn);
    }

    @Transactional
    public SaleDto.SaleResponse checkout(SaleDto.CheckoutRequest req) {
        AuthUser au = SecurityUtil.current();
        Branch branch = branchResolver.resolve(au);
        Pricing pr = price(req, au, branch, true);
        BigDecimal grand = pr.grand;

        // ---- payment validation ----
        List<SaleDto.PaymentInput> pins = req.payments() == null ? List.of() : req.payments();
        BigDecimal tendered = Money.ZERO, cash = Money.ZERO, nonCash = Money.ZERO;
        Set<PaymentMethod> seen = EnumSet.noneOf(PaymentMethod.class);
        for (SaleDto.PaymentInput pi : pins) {
            if (!seen.add(pi.method())) throw ApiException.badRequest("DUPLICATE_PAYMENT_METHOD", "Use each payment method only once per sale");
            BigDecimal amt = Money.round(pi.amount());
            if (amt.signum() <= 0) throw ApiException.badRequest("INVALID_PAYMENT", "Payment amounts must be positive");
            tendered = tendered.add(amt);
            if (pi.method() == PaymentMethod.CASH) cash = cash.add(amt);
            else {
                if (pi.referenceNo() == null || pi.referenceNo().isBlank())
                    throw ApiException.badRequest("REFERENCE_REQUIRED", "A transaction reference number is required for " + pi.method());
                nonCash = nonCash.add(amt);
            }
        }
        if (grand.signum() == 0) {
            if (!pins.isEmpty()) throw ApiException.badRequest("PAYMENT_NOT_REQUIRED", "This sale has no amount due");
        } else {
            if (tendered.compareTo(grand) < 0) throw ApiException.badRequest("INSUFFICIENT_PAYMENT", "Payment of " + tendered + " is less than the amount due " + grand);
            if (nonCash.compareTo(grand) > 0) throw ApiException.badRequest("INVALID_PAYMENT", "Card/UPI/bank amounts cannot exceed the amount due");
            if (nonCash.compareTo(grand) == 0 && cash.signum() > 0) throw ApiException.badRequest("INVALID_PAYMENT", "Cash is not needed: other methods already cover the total");
        }
        BigDecimal change = grand.signum() == 0 ? Money.ZERO : tendered.subtract(grand);   // always <= cash tendered by the checks above

        // ---- build sale ----
        Sale s = new Sale();
        s.setInvoiceNo(invoiceNumbers.next(branch));
        s.setBranch(branch); s.setCustomer(pr.customer); s.setCashier(users.getReferenceById(au.id())); s.setCoupon(pr.coupon);
        s.setStatus(SaleStatus.COMPLETED);
        s.setSubtotal(pr.subtotal); s.setDiscountTotal(pr.discountTotal); s.setTaxTotal(pr.taxTotal); s.setGrandTotal(grand);
        s.setAmountPaid(tendered); s.setChangeGiven(change);
        s.setLoyaltyPointsEarned(pr.pointsToEarn); s.setLoyaltyPointsRedeemed(pr.pointsUsed);
        for (Line l : pr.lines) {
            SaleItem si = new SaleItem();
            si.setSale(s); si.setProduct(l.product); si.setProductName(l.product.getName()); si.setSku(l.product.getSku());
            si.setQuantity(l.qty); si.setUnitPrice(l.unit); si.setUnitCost(l.product.getPurchasePrice());
            si.setDiscountAmount(l.discount); si.setTaxPercent(l.product.getTaxPercent()); si.setTaxAmount(l.tax); si.setLineTotal(l.total);
            s.getItems().add(si);
        }
        User receiver = users.getReferenceById(au.id());
        for (SaleDto.PaymentInput pi : pins) {
            Payment p = new Payment();
            p.setSale(s); p.setMethod(pi.method()); p.setReceivedBy(receiver);
            p.setAmount(pi.method() == PaymentMethod.CASH ? Money.round(pi.amount()).subtract(change) : Money.round(pi.amount()));   // cash recorded net of change
            p.setReferenceNo(pi.referenceNo() == null || pi.referenceNo().isBlank() ? null : pi.referenceNo().trim());
            // No payment gateway is integrated: card/UPI/bank entries are cashier-recorded, never independently verified.
            p.setVerification(pi.method() == PaymentMethod.CASH ? "NOT_APPLICABLE" : "MANUAL_UNVERIFIED");
            s.getPayments().add(p);
        }
        sales.saveAndFlush(s);
        for (Payment p : s.getPayments()) {
            PaymentAllocation a = new PaymentAllocation();
            a.setPayment(p); a.setSale(s); a.setAllocatedAmount(p.getAmount());
            allocations.save(a);
        }
        // ---- stock (rows already locked in price()) ----
        for (Line l : pr.lines) stock.apply(l.inv, -l.qty, MovementType.SALE, "SALE", s.getId(), au.id(), "Invoice " + s.getInvoiceNo());
        // ---- coupon + loyalty ----
        if (pr.coupon != null) {
            pr.coupon.setUsedCount(pr.coupon.getUsedCount() + 1);
            CouponUsage cu = new CouponUsage();
            cu.setCoupon(pr.coupon); cu.setSale(s); cu.setCustomer(pr.customer); cu.setDiscountApplied(pr.couponDisc);
            couponUsages.save(cu);
        }
        if (pr.customer != null) pr.customer.setLoyaltyPoints(pr.customer.getLoyaltyPoints() - pr.pointsUsed + pr.pointsToEarn);
        notifications.notify(NotificationType.SALE, "Sale completed", s.getInvoiceNo() + " - total " + grand + " by " + au.username(), "ADMIN,MANAGER", null);
        audit.log("SALE_CREATED", "Sale", s.getId(), s.getInvoiceNo() + " total " + grand + ", " + pr.lines.size() + " line(s), paid " + tendered + ", change " + change);
        return SaleDto.SaleResponse.from(s);
    }

    private void assertVisible(Sale s, AuthUser u) {
        if (!u.isManagement() && !s.getCashier().getId().equals(u.id())) throw ApiException.forbidden("FORBIDDEN", "You can only view your own sales");
    }

    @Transactional(readOnly = true)
    public PageResponse<SaleDto.SaleSummary> search(String q, LocalDate from, LocalDate to, Long cashierId, SaleStatus status, Long customerId,
                                                    PaymentMethod method, int page, int size) {
        AuthUser u = SecurityUtil.current();
        Long cashier = u.isManagement() ? cashierId : u.id();   // cashiers only ever see their own sales
        Page<Sale> p = sales.search(PageUtil.like(q), PageUtil.from(from), PageUtil.to(to), cashier, status, customerId, method,
                PageUtil.of(page, size, "createdAt,desc", Set.of("createdAt", "grandTotal", "id"), "createdAt,desc"));
        return PageResponse.of(p, SaleDto.SaleSummary::from);
    }

    @Transactional(readOnly = true)
    public SaleDto.SaleResponse get(Long id) {
        Sale s = sales.findById(id).orElseThrow(() -> ApiException.notFound("Sale"));
        assertVisible(s, SecurityUtil.current());
        return SaleDto.SaleResponse.from(s);
    }

    @Transactional(readOnly = true)
    public SaleDto.SaleResponse getByInvoice(String invoiceNo) {
        Sale s = sales.findByInvoiceNo(invoiceNo.trim()).orElseThrow(() -> ApiException.notFound("Invoice " + invoiceNo));
        assertVisible(s, SecurityUtil.current());
        return SaleDto.SaleResponse.from(s);
    }

    /** Voiding keeps the record (never deleted): stock is restored, points reversed, payments marked refunded. Only untouched COMPLETED sales. */
    @Transactional
    public SaleDto.SaleResponse voidSale(Long id, String reason) {
        AuthUser u = SecurityUtil.current();
        Sale s = sales.lockById(id).orElseThrow(() -> ApiException.notFound("Sale"));
        if (s.getStatus() != SaleStatus.COMPLETED) throw ApiException.conflict("INVALID_STATE", "Only COMPLETED sales without returns can be voided (this sale is " + s.getStatus() + ")");
        s.getItems().stream().sorted(Comparator.comparing(i -> i.getProduct().getId())).forEach(i ->
                stock.change(i.getProduct().getId(), s.getBranch().getId(), i.getQuantity(), MovementType.VOID_RESTOCK, "SALE", s.getId(), u.id(), "Void " + s.getInvoiceNo()));
        s.setStatus(SaleStatus.VOIDED); s.setVoidReason(reason.trim());
        s.getPayments().forEach(p -> p.setStatus("REFUNDED"));
        if (s.getCustomer() != null) {
            Customer c = customers.lockById(s.getCustomer().getId()).orElseThrow();
            c.setLoyaltyPoints(Math.max(0, c.getLoyaltyPoints() - s.getLoyaltyPointsEarned() + s.getLoyaltyPointsRedeemed()));
        }
        if (s.getCoupon() != null) coupons.lockByCode(s.getCoupon().getCode()).ifPresent(c -> c.setUsedCount(Math.max(0, c.getUsedCount() - 1)));
        notifications.notify(NotificationType.SYSTEM, "Sale voided", s.getInvoiceNo() + " voided by " + u.username() + ": " + reason, "ADMIN,MANAGER", null);
        audit.log("SALE_VOIDED", "Sale", id, s.getInvoiceNo() + " - " + reason);
        return SaleDto.SaleResponse.from(s);
    }
}
