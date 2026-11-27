package com.retailmanagement.dto;

import com.retailmanagement.entity.Purchase;
import com.retailmanagement.entity.PurchaseItem;
import com.retailmanagement.enums.PurchaseStatus;
import com.retailmanagement.util.Money;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class PurchaseDto {
    private PurchaseDto() { }

    public record ItemRequest(@NotNull Long productId, @NotNull @Min(1) Integer quantity,
                              @NotNull @DecimalMin(value = "0.00", message = "Unit price cannot be negative") BigDecimal unitPrice,
                              @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal taxPercent) { }

    public record Request(@NotNull Long supplierId, LocalDate expectedDate, @Size(max = 300) String remarks, @NotEmpty List<@Valid ItemRequest> items) { }
    public record ReceiveItem(@NotNull Long purchaseItemId, @NotNull @Min(1) Integer quantity) { }
    public record ReceiveRequest(@NotEmpty List<@Valid ReceiveItem> items, @Size(max = 300) String remarks) { }
    public record PaymentRequest(@NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal amount) { }

    public record ItemResponse(Long id, Long productId, String productName, String sku, int quantityOrdered, int quantityReceived,
                               int outstanding, BigDecimal unitPrice, BigDecimal taxPercent, BigDecimal lineTotal) {
        public static ItemResponse from(PurchaseItem i) {
            BigDecimal net = i.getUnitPrice().multiply(BigDecimal.valueOf(i.getQuantityOrdered()));
            return new ItemResponse(i.getId(), i.getProduct().getId(), i.getProduct().getName(), i.getProduct().getSku(), i.getQuantityOrdered(),
                    i.getQuantityReceived(), i.getQuantityOrdered() - i.getQuantityReceived(), i.getUnitPrice(), i.getTaxPercent(),
                    Money.round(net.add(Money.pct(net, i.getTaxPercent()))));
        }
    }

    public record Response(Long id, String purchaseNo, Long supplierId, String supplierName, String branchName, PurchaseStatus status,
                           BigDecimal subtotal, BigDecimal taxTotal, BigDecimal totalAmount, BigDecimal amountPaid, BigDecimal balance,
                           String createdBy, String approvedBy, LocalDate expectedDate, String remarks, LocalDateTime createdAt, List<ItemResponse> items) {
        public static Response from(Purchase p) {
            return new Response(p.getId(), p.getPurchaseNo(), p.getSupplier().getId(), p.getSupplier().getCompanyName(), p.getBranch().getName(),
                    p.getStatus(), p.getSubtotal(), p.getTaxTotal(), p.getTotalAmount(), p.getAmountPaid(), p.getTotalAmount().subtract(p.getAmountPaid()),
                    p.getCreatedBy().getUsername(), p.getApprovedBy() == null ? null : p.getApprovedBy().getUsername(),
                    p.getExpectedDate(), p.getRemarks(), p.getCreatedAt(), p.getItems().stream().map(ItemResponse::from).toList());
        }
    }
}
