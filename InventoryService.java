package com.retailmanagement.service;

import com.retailmanagement.dto.InventoryDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.ProductDto;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.MovementType;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.AuthUser;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.DocNumbers;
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
public class InventoryService {
    private final InventoryRepository inventory;
    private final StockMovementRepository movements;
    private final StockTransferRepository transfers;
    private final ProductRepository products;
    private final BranchRepository branches;
    private final StockService stock;
    private final ProductService productService;
    private final BranchResolver branchResolver;
    private final SettingService settings;
    private final AuditService audit;
    private final NotificationService notifications;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;

    @Transactional(readOnly = true)
    public PageResponse<InventoryDto.Row> browse(String q, boolean lowOnly, int page, int size, String sort) {
        Branch b = branchResolver.resolve(SecurityUtil.current());
        Set<String> allowed = Set.of("quantity", "product.name", "id");
        Page<Inventory> p = inventory.browse(b.getId(), PageUtil.like(q), lowOnly, PageUtil.of(page, size, sort, allowed, "product.name,asc"));
        return PageResponse.of(p, InventoryDto.Row::from);
    }

    @Transactional(readOnly = true)
    public InventoryDto.Valuation valuation() {
        Branch b = branchResolver.resolve(SecurityUtil.current());
        long units = 0; BigDecimal cost = BigDecimal.ZERO, retail = BigDecimal.ZERO; long distinct = 0;
        for (Inventory i : inventory.browse(b.getId(), "%", false, org.springframework.data.domain.Pageable.unpaged())) {
            if (i.getQuantity() <= 0) continue;
            distinct++; units += i.getQuantity();
            cost = cost.add(i.getProduct().getPurchasePrice().multiply(BigDecimal.valueOf(i.getQuantity())));
            retail = retail.add(i.getProduct().getSellingPrice().multiply(BigDecimal.valueOf(i.getQuantity())));
        }
        return new InventoryDto.Valuation(distinct, units, cost, retail);
    }

    /**
     * Manual stock adjustments. The inventory row is locked first, so the "previous quantity" recorded in the
     * movement is always the true value at the moment of change.
     */
    @Transactional
    public InventoryDto.Row adjust(InventoryDto.AdjustRequest r) {
        AuthUser u = SecurityUtil.current();
        Branch b = branchResolver.resolve(u);
        Product p = products.findById(r.productId()).orElseThrow(() -> ApiException.notFound("Product"));
        String type = r.type();
        if (!type.equals("ADD") && (r.remarks() == null || r.remarks().isBlank()))
            throw ApiException.badRequest("REMARKS_REQUIRED", "Remarks are required for this adjustment type");
        if (!type.equals("SET") && r.quantity() == 0) throw ApiException.badRequest("INVALID_QUANTITY", "Quantity must be greater than zero");
        Inventory inv = stock.lock(p.getId(), b.getId());
        int delta; MovementType mt;
        switch (type) {
            case "ADD" -> { delta = r.quantity(); mt = MovementType.ADJUSTMENT_ADD; }
            case "REDUCE" -> { delta = -r.quantity(); mt = MovementType.ADJUSTMENT_REDUCE; }
            case "DAMAGE" -> { delta = -r.quantity(); mt = MovementType.DAMAGE; }
            case "EXPIRED" -> { delta = -r.quantity(); mt = MovementType.EXPIRED; }
            default -> { delta = r.quantity() - inv.getQuantity(); mt = MovementType.ADJUSTMENT_SET; }   // SET = stock-take count
        }
        stock.apply(inv, delta, mt, "ADJUSTMENT", null, u.id(), r.remarks());
        audit.log("INVENTORY_ADJUSTED", "Product", p.getId(), type + " " + r.quantity() + " of " + p.getSku() + " (" + (r.remarks() == null ? "" : r.remarks()) + ")");
        return InventoryDto.Row.from(inv);
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryDto.MovementResponse> movements(Long productId, MovementType type, LocalDate from, LocalDate to, int page, int size) {
        Page<StockMovement> p = movements.search(productId, type, PageUtil.from(from), PageUtil.to(to),
                PageUtil.of(page, size, "createdAt,desc", Set.of("createdAt", "id"), "createdAt,desc"));
        return PageResponse.of(p, InventoryDto.MovementResponse::from);
    }

    @Transactional(readOnly = true)
    public List<ProductDto.Response> expiring(int days) {
        Branch b = branchResolver.resolve(SecurityUtil.current());
        List<Product> list = products.findExpiringBefore(LocalDate.now().plusDays(days));
        return productService.toResponses(list, b.getId()).stream().filter(r -> r.currentStock() > 0).toList();
    }

    /** Branch-to-branch transfer: rows are locked in a fixed branch-id order per product to avoid deadlocks. */
    @Transactional
    public InventoryDto.TransferResponse transfer(InventoryDto.TransferRequest r) {
        AuthUser u = SecurityUtil.current();
        if (r.fromBranchId().equals(r.toBranchId())) throw ApiException.badRequest("SAME_BRANCH", "Source and destination branches must differ");
        Branch from = branches.findById(r.fromBranchId()).orElseThrow(() -> ApiException.notFound("Source branch"));
        Branch to = branches.findById(r.toBranchId()).orElseThrow(() -> ApiException.notFound("Destination branch"));
        StockTransfer t = new StockTransfer();
        t.setTransferNo(DocNumbers.next("TRF")); t.setFromBranch(from); t.setToBranch(to);
        t.setCreatedBy(users.getReferenceById(u.id())); t.setRemarks(r.remarks());
        TreeMap<Long, Integer> qty = new TreeMap<>();   // sorted product ids => consistent lock order
        r.items().forEach(i -> qty.merge(i.productId(), i.quantity(), Integer::sum));
        transfers.save(t);
        for (var e : qty.entrySet()) {
            Product p = products.findById(e.getKey()).orElseThrow(() -> ApiException.notFound("Product " + e.getKey()));
            Inventory src, dst;
            if (from.getId() < to.getId()) { src = stock.lock(p.getId(), from.getId()); dst = stock.lock(p.getId(), to.getId()); }
            else { dst = stock.lock(p.getId(), to.getId()); src = stock.lock(p.getId(), from.getId()); }
            stock.apply(src, -e.getValue(), MovementType.TRANSFER_OUT, "TRANSFER", t.getId(), u.id(), "To " + to.getName());
            stock.apply(dst, e.getValue(), MovementType.TRANSFER_IN, "TRANSFER", t.getId(), u.id(), "From " + from.getName());
            StockTransferItem it = new StockTransferItem();
            it.setTransfer(t); it.setProduct(p); it.setQuantity(e.getValue());
            t.getItems().add(it);
        }
        audit.log("STOCK_TRANSFERRED", "StockTransfer", t.getId(), t.getTransferNo() + " " + from.getCode() + " -> " + to.getCode() + ", " + qty.size() + " product(s)");
        return InventoryDto.TransferResponse.from(t);
    }

    @Transactional(readOnly = true)
    public PageResponse<InventoryDto.TransferResponse> listTransfers(int page, int size) {
        return PageResponse.of(transfers.findAll(PageUtil.of(page, size, "id,desc", Set.of("id"), "id,desc")), InventoryDto.TransferResponse::from);
    }

    /** Daily sweep: expiring-soon alerts (one unresolved alert per product) and housekeeping of expired refresh tokens. */
    @org.springframework.scheduling.annotation.Scheduled(initialDelay = 60_000, fixedDelay = 86_400_000)
    @Transactional
    public void dailySweep() {
        int days = settings.getDecimal("expiry.alert_days", "30").intValue();
        for (Product p : products.findExpiringBefore(LocalDate.now().plusDays(days))) {
            boolean expired = p.getExpiryDate().isBefore(LocalDate.now());
            notifications.notify(com.retailmanagement.enums.NotificationType.EXPIRING, expired ? "Product expired" : "Product expiring soon",
                    p.getName() + " (" + p.getSku() + ") " + (expired ? "expired on " : "expires on ") + p.getExpiryDate(),
                    NotificationService.OPS, "EXP:" + p.getId());
        }
        refreshTokens.deleteExpired(java.time.LocalDateTime.now());
    }
}
