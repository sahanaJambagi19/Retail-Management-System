package com.retailmanagement.service;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.PurchaseDto;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.*;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.AuthUser;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.DocNumbers;
import com.retailmanagement.util.Money;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
@RequiredArgsConstructor
public class PurchaseService {
    private final PurchaseRepository purchases;
    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final UserRepository users;
    private final StockService stock;
    private final BranchResolver branchResolver;
    private final NotificationService notifications;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<PurchaseDto.Response> list(String q, PurchaseStatus status, Long supplierId, LocalDate from, LocalDate to, int page, int size) {
        Page<Purchase> p = purchases.search(PageUtil.like(q), status, supplierId, PageUtil.from(from), PageUtil.to(to),
                PageUtil.of(page, size, "createdAt,desc", Set.of("createdAt", "totalAmount", "id"), "createdAt,desc"));
        return PageResponse.of(p, PurchaseDto.Response::from);
    }

    @Transactional(readOnly = true)
    public PurchaseDto.Response get(Long id) { return PurchaseDto.Response.from(find(id)); }

    public Purchase find(Long id) { return purchases.findById(id).orElseThrow(() -> ApiException.notFound("Purchase")); }

    /** Totals are always derived from the line items (never trusted from the client). */
    private void recalc(Purchase p) {
        BigDecimal sub = BigDecimal.ZERO, tax = BigDecimal.ZERO;
        for (PurchaseItem i : p.getItems()) {
            BigDecimal net = Money.round(i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantityOrdered())));
            sub = sub.add(net); tax = tax.add(Money.pct(net, i.getTaxPercent()));
        }
        p.setSubtotal(Money.round(sub)); p.setTaxTotal(Money.round(tax)); p.setTotalAmount(Money.round(sub.add(tax)));
    }

    private void fillItems(Purchase p, PurchaseDto.Request r) {
        Set<Long> seen = new HashSet<>();
        for (PurchaseDto.ItemRequest ir : r.items()) {
            if (!seen.add(ir.productId())) throw ApiException.badRequest("DUPLICATE_PRODUCT", "Each product may appear only once in a purchase order");
            Product prod = products.findById(ir.productId()).orElseThrow(() -> ApiException.badRequest("INVALID_PRODUCT", "Product " + ir.productId() + " not found"));
            PurchaseItem it = new PurchaseItem();
            it.setPurchase(p); it.setProduct(prod); it.setQuantityOrdered(ir.quantity()); it.setUnitPrice(ir.unitPrice());
            it.setTaxPercent(ir.taxPercent() == null ? prod.getTaxPercent() : ir.taxPercent());
            p.getItems().add(it);
        }
        recalc(p);
    }

    @Transactional
    public PurchaseDto.Response create(PurchaseDto.Request r) {
        AuthUser u = SecurityUtil.current();
        Supplier s = suppliers.findById(r.supplierId()).orElseThrow(() -> ApiException.badRequest("INVALID_SUPPLIER", "Supplier not found"));
        if (s.getStatus() != EntityStatus.ACTIVE) throw ApiException.badRequest("SUPPLIER_INACTIVE", "Supplier is inactive");
        Purchase p = new Purchase();
        p.setPurchaseNo(DocNumbers.next("PO")); p.setSupplier(s); p.setBranch(branchResolver.resolve(u));
        p.setCreatedBy(users.getReferenceById(u.id())); p.setExpectedDate(r.expectedDate()); p.setRemarks(r.remarks());
        fillItems(p, r);
        purchases.save(p);
        notifications.notify(NotificationType.PURCHASE_CREATED, "New purchase order", p.getPurchaseNo() + " for " + s.getCompanyName() + " totalling " + p.getTotalAmount() + " awaits approval", "ADMIN,MANAGER", null);
        audit.log("PURCHASE_CREATED", "Purchase", p.getId(), p.getPurchaseNo() + " total " + p.getTotalAmount());
        return PurchaseDto.Response.from(p);
    }

    @Transactional
    public PurchaseDto.Response update(Long id, PurchaseDto.Request r) {
        Purchase p = purchases.lockById(id).orElseThrow(() -> ApiException.notFound("Purchase"));
        if (p.getStatus() != PurchaseStatus.DRAFT) throw ApiException.conflict("NOT_EDITABLE", "Only DRAFT purchase orders can be edited");
        p.setSupplier(suppliers.findById(r.supplierId()).orElseThrow(() -> ApiException.badRequest("INVALID_SUPPLIER", "Supplier not found")));
        p.setExpectedDate(r.expectedDate()); p.setRemarks(r.remarks());
        p.getItems().clear();
        purchases.flush();
        fillItems(p, r);
        audit.log("PURCHASE_UPDATED", "Purchase", id, p.getPurchaseNo());
        return PurchaseDto.Response.from(p);
    }

    /** Manager approval: DRAFT -> ORDERED. Stock is NOT touched here. */
    @Transactional
    public PurchaseDto.Response order(Long id) {
        AuthUser u = SecurityUtil.current();
        Purchase p = purchases.lockById(id).orElseThrow(() -> ApiException.notFound("Purchase"));
        if (p.getStatus() != PurchaseStatus.DRAFT) throw ApiException.conflict("INVALID_STATE", "Only DRAFT orders can be approved");
        p.setStatus(PurchaseStatus.ORDERED); p.setApprovedBy(users.getReferenceById(u.id()));
        audit.log("PURCHASE_APPROVED", "Purchase", id, p.getPurchaseNo());
        return PurchaseDto.Response.from(p);
    }

    /**
     * Goods receipt. The purchase row is locked, so two people receiving the same order at once are serialised and the
     * second sees the updated received quantities; receiving more than the outstanding quantity is rejected.
     */
    @Transactional
    public PurchaseDto.Response receive(Long id, PurchaseDto.ReceiveRequest r) {
        AuthUser u = SecurityUtil.current();
        Purchase p = purchases.lockById(id).orElseThrow(() -> ApiException.notFound("Purchase"));
        if (p.getStatus() != PurchaseStatus.ORDERED && p.getStatus() != PurchaseStatus.PARTIALLY_RECEIVED)
            throw ApiException.conflict("INVALID_STATE", "Only approved (ORDERED / PARTIALLY_RECEIVED) orders can receive stock; this order is " + p.getStatus());
        Map<Long, PurchaseItem> byId = new HashMap<>();
        p.getItems().forEach(i -> byId.put(i.getId(), i));
        Map<Long, Integer> qtyByItem = new LinkedHashMap<>();
        for (PurchaseDto.ReceiveItem ri : r.items()) {
            if (!byId.containsKey(ri.purchaseItemId())) throw ApiException.badRequest("INVALID_ITEM", "Item " + ri.purchaseItemId() + " does not belong to this order");
            qtyByItem.merge(ri.purchaseItemId(), ri.quantity(), Integer::sum);
        }
        for (var e : qtyByItem.entrySet()) {
            PurchaseItem it = byId.get(e.getKey());
            int outstanding = it.getQuantityOrdered() - it.getQuantityReceived();
            if (e.getValue() > outstanding)
                throw ApiException.badRequest("OVER_RECEIVE", "Cannot receive " + e.getValue() + " of '" + it.getProduct().getName() + "': only " + outstanding + " outstanding");
        }
        // apply in product-id order for a consistent lock order across concurrent transactions
        qtyByItem.entrySet().stream().sorted(Comparator.comparing(e -> byId.get(e.getKey()).getProduct().getId())).forEach(e -> {
            PurchaseItem it = byId.get(e.getKey());
            stock.change(it.getProduct().getId(), p.getBranch().getId(), e.getValue(), MovementType.PURCHASE_RECEIPT, "PURCHASE", p.getId(), u.id(),
                    p.getPurchaseNo() + (r.remarks() == null ? "" : " - " + r.remarks()));
            it.setQuantityReceived(it.getQuantityReceived() + e.getValue());
        });
        boolean all = p.getItems().stream().allMatch(i -> i.getQuantityReceived() == i.getQuantityOrdered());
        p.setStatus(all ? PurchaseStatus.RECEIVED : PurchaseStatus.PARTIALLY_RECEIVED);
        notifications.notify(NotificationType.PURCHASE_RECEIVED, "Stock received", p.getPurchaseNo() + " is now " + p.getStatus(), "ADMIN,MANAGER,INVENTORY_STAFF", null);
        audit.log("PURCHASE_RECEIVED", "Purchase", id, p.getPurchaseNo() + " -> " + p.getStatus() + ", lines: " + qtyByItem);
        return PurchaseDto.Response.from(p);
    }

    @Transactional
    public PurchaseDto.Response cancel(Long id) {
        Purchase p = purchases.lockById(id).orElseThrow(() -> ApiException.notFound("Purchase"));
        if (p.getStatus() != PurchaseStatus.DRAFT && p.getStatus() != PurchaseStatus.ORDERED)
            throw ApiException.conflict("INVALID_STATE", "Orders that are " + p.getStatus() + " cannot be cancelled");
        if (p.getItems().stream().anyMatch(i -> i.getQuantityReceived() > 0)) throw ApiException.conflict("ALREADY_RECEIVED", "Stock has already been received against this order");
        p.setStatus(PurchaseStatus.CANCELLED);
        audit.log("PURCHASE_CANCELLED", "Purchase", id, p.getPurchaseNo());
        return PurchaseDto.Response.from(p);
    }

    /** Records a payment made to the supplier against this order (tracks supplier outstanding). */
    @Transactional
    public PurchaseDto.Response pay(Long id, BigDecimal amount) {
        Purchase p = purchases.lockById(id).orElseThrow(() -> ApiException.notFound("Purchase"));
        if (p.getStatus() == PurchaseStatus.DRAFT || p.getStatus() == PurchaseStatus.CANCELLED)
            throw ApiException.conflict("INVALID_STATE", "Payments can only be recorded against approved orders");
        BigDecimal balance = p.getTotalAmount().subtract(p.getAmountPaid());
        if (amount.compareTo(balance) > 0) throw ApiException.badRequest("OVERPAYMENT", "Payment exceeds the outstanding balance of " + balance);
        p.setAmountPaid(p.getAmountPaid().add(Money.round(amount)));
        audit.log("SUPPLIER_PAYMENT", "Purchase", id, p.getPurchaseNo() + " paid " + amount);
        return PurchaseDto.Response.from(p);
    }
}
