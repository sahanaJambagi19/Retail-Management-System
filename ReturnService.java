package com.retailmanagement.service;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.ReturnDto;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

@Service
@RequiredArgsConstructor
public class ReturnService {
    private final SaleRepository sales;
    private final SaleReturnRepository returns;
    private final ReturnItemRepository returnItems;
    private final RefundRepository refunds;
    private final CustomerRepository customers;
    private final UserRepository users;
    private final StockService stock;
    private final NotificationService notifications;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<ReturnDto.Response> list(String q, int page, int size) {
        return PageResponse.of(returns.search(PageUtil.like(q), PageUtil.of(page, size, "id,desc", Set.of("id", "createdAt"), "id,desc")), ReturnDto.Response::from);
    }

    @Transactional(readOnly = true)
    public ReturnDto.Response get(Long id) { return ReturnDto.Response.from(returns.findById(id).orElseThrow(() -> ApiException.notFound("Return"))); }

    /**
     * The sale row is locked, so concurrent return requests for the same invoice are serialised and the
     * "already returned" quantities are always current. Only items flagged resellable go back into sellable stock.
     */
    @Transactional
    public ReturnDto.Response process(ReturnDto.Request r) {
        AuthUser u = SecurityUtil.current();
        Sale s = sales.lockById(r.saleId()).orElseThrow(() -> ApiException.notFound("Sale"));
        if (s.getStatus() != SaleStatus.COMPLETED && s.getStatus() != SaleStatus.PARTIALLY_RETURNED)
            throw ApiException.conflict("INVALID_STATE", "Returns are not possible for a sale that is " + s.getStatus());
        if (r.refundMethod() != PaymentMethod.CASH && (r.refundReference() == null || r.refundReference().isBlank()))
            throw ApiException.badRequest("REFERENCE_REQUIRED", "A reference number is required for " + r.refundMethod() + " refunds");

        Map<Long, SaleItem> byId = new HashMap<>();
        s.getItems().forEach(i -> byId.put(i.getId(), i));
        Map<Long, ReturnDto.ItemRequest> req = new LinkedHashMap<>();
        for (ReturnDto.ItemRequest ir : r.items()) {
            if (req.putIfAbsent(ir.saleItemId(), ir) != null) throw ApiException.badRequest("DUPLICATE_ITEM", "Each item may appear only once in a return");
            SaleItem si = byId.get(ir.saleItemId());
            if (si == null) throw ApiException.badRequest("INVALID_ITEM", "Item " + ir.saleItemId() + " is not part of this invoice");
            int eligible = si.getQuantity() - si.getReturnedQuantity();
            if (ir.quantity() > eligible)
                throw ApiException.badRequest("INVALID_RETURN_QUANTITY", "Cannot return " + ir.quantity() + " of '" + si.getProductName() + "': only " + eligible + " eligible");
        }
        SaleReturn ret = new SaleReturn();
        ret.setReturnNo(DocNumbers.next("RET")); ret.setSale(s); ret.setProcessedBy(users.getReferenceById(u.id()));
        ret.setReason(r.reason().trim()); ret.setTotalRefund(Money.ZERO);
        returns.saveAndFlush(ret);

        BigDecimal total = Money.ZERO;
        List<ReturnDto.ItemRequest> ordered = new ArrayList<>(req.values());
        ordered.sort(Comparator.comparing(ir -> byId.get(ir.saleItemId()).getProduct().getId()));   // consistent stock lock order
        for (ReturnDto.ItemRequest ir : ordered) {
            SaleItem si = byId.get(ir.saleItemId());
            int remainingAfter = si.getQuantity() - si.getReturnedQuantity() - ir.quantity();
            BigDecimal refund = remainingAfter == 0
                    ? si.getLineTotal().subtract(returnItems.sumRefunded(si.getId()))   // last units absorb rounding so refunds sum exactly to the line total
                    : Money.round(si.getLineTotal().multiply(BigDecimal.valueOf(ir.quantity())).divide(BigDecimal.valueOf(si.getQuantity()), 6, RoundingMode.HALF_UP));
            ReturnItem ri = new ReturnItem();
            ri.setSaleReturn(ret); ri.setSaleItem(si); ri.setQuantity(ir.quantity()); ri.setRefundAmount(refund); ri.setResellable(ir.resellable());
            ret.getItems().add(ri);
            si.setReturnedQuantity(si.getReturnedQuantity() + ir.quantity());
            if (ir.resellable())
                stock.change(si.getProduct().getId(), s.getBranch().getId(), ir.quantity(), MovementType.RETURN_RESTOCK, "RETURN", ret.getId(), u.id(), "Return " + ret.getReturnNo());
            total = total.add(refund);
        }
        ret.setTotalRefund(total);
        if (total.signum() > 0) {
            Refund rf = new Refund();
            rf.setSaleReturn(ret); rf.setMethod(r.refundMethod()); rf.setAmount(total); rf.setRefundedBy(users.getReferenceById(u.id()));
            rf.setReferenceNo(r.refundReference() == null || r.refundReference().isBlank() ? null : r.refundReference().trim());
            refunds.save(rf);
        }
        boolean all = s.getItems().stream().allMatch(i -> i.getReturnedQuantity() == i.getQuantity());
        s.setStatus(all ? SaleStatus.RETURNED : SaleStatus.PARTIALLY_RETURNED);
        s.getPayments().forEach(p -> p.setStatus(all ? "REFUNDED" : "PARTIALLY_REFUNDED"));
        if (s.getCustomer() != null && s.getLoyaltyPointsEarned() > 0 && s.getGrandTotal().signum() > 0) {
            Customer c = customers.lockById(s.getCustomer().getId()).orElseThrow();
            int reverse = BigDecimal.valueOf(s.getLoyaltyPointsEarned()).multiply(total).divide(s.getGrandTotal(), 0, RoundingMode.DOWN).intValue();
            c.setLoyaltyPoints(Math.max(0, c.getLoyaltyPoints() - reverse));
        }
        notifications.notify(NotificationType.RETURN, "Return processed", ret.getReturnNo() + " for " + s.getInvoiceNo() + ": refund " + total, "ADMIN,MANAGER", null);
        audit.log("RETURN_PROCESSED", "Return", ret.getId(), ret.getReturnNo() + " on " + s.getInvoiceNo() + ", refund " + total + " via " + r.refundMethod());
        return ReturnDto.Response.from(ret);
    }
}
