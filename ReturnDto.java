package com.retailmanagement.dto;

import com.retailmanagement.entity.*;
import com.retailmanagement.enums.PaymentMethod;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class ReturnDto {
    private ReturnDto() { }

    public record ItemRequest(@NotNull Long saleItemId, @NotNull @Min(1) Integer quantity, boolean resellable) { }
    public record Request(@NotNull Long saleId, @NotBlank @Size(max = 300) String reason, @NotEmpty List<@Valid ItemRequest> items,
                          @NotNull PaymentMethod refundMethod, @Size(max = 80) String refundReference) { }

    public record ItemResponse(String productName, String sku, int quantity, BigDecimal refundAmount, boolean resellable) { }
    public record Response(Long id, String returnNo, Long saleId, String invoiceNo, String processedBy, String reason, BigDecimal totalRefund,
                           LocalDateTime createdAt, List<ItemResponse> items) {
        public static Response from(SaleReturn r) {
            return new Response(r.getId(), r.getReturnNo(), r.getSale().getId(), r.getSale().getInvoiceNo(), r.getProcessedBy().getFullName(), r.getReason(),
                    r.getTotalRefund(), r.getCreatedAt(),
                    r.getItems().stream().map(i -> new ItemResponse(i.getSaleItem().getProductName(), i.getSaleItem().getSku(), i.getQuantity(), i.getRefundAmount(), i.isResellable())).toList());
        }
    }
}
