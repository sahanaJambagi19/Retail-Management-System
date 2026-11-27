package com.retailmanagement.dto;

import com.retailmanagement.entity.*;
import com.retailmanagement.enums.PaymentMethod;
import com.retailmanagement.enums.SaleStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class SaleDto {
    private SaleDto() { }

    public record CheckoutItem(@NotNull Long productId, @NotNull @Min(1) Integer quantity) { }
    public record PaymentInput(@NotNull PaymentMethod method, @NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal amount, @Size(max = 80) String referenceNo) { }
    public record CheckoutRequest(Long customerId, @Size(max = 40) String couponCode,
                                  @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal manualDiscountPercent, @Min(0) Integer redeemPoints,
                                  @NotEmpty List<@Valid CheckoutItem> items, List<@Valid PaymentInput> payments) { }
    public record VoidRequest(@NotBlank @Size(max = 300) String reason) { }

    public record QuoteLine(Long productId, String name, String sku, int quantity, BigDecimal unitPrice, BigDecimal discount, BigDecimal taxPercent,
                            BigDecimal tax, BigDecimal lineTotal, int available) { }
    public record Quote(List<QuoteLine> lines, BigDecimal subtotal, BigDecimal discountTotal, BigDecimal taxTotal, BigDecimal grandTotal,
                        BigDecimal customerDiscount, BigDecimal manualDiscount, BigDecimal couponDiscount, BigDecimal pointsDiscount,
                        int pointsUsed, int pointsToEarn) { }

    public record ItemResponse(Long id, Long productId, String productName, String sku, int quantity, int returnedQuantity, BigDecimal unitPrice,
                               BigDecimal discountAmount, BigDecimal taxPercent, BigDecimal taxAmount, BigDecimal lineTotal) {
        public static ItemResponse from(SaleItem i) {
            return new ItemResponse(i.getId(), i.getProduct().getId(), i.getProductName(), i.getSku(), i.getQuantity(), i.getReturnedQuantity(), i.getUnitPrice(),
                    i.getDiscountAmount(), i.getTaxPercent(), i.getTaxAmount(), i.getLineTotal());
        }
    }

    public record PaymentResponse(Long id, Long saleId, String invoiceNo, PaymentMethod method, BigDecimal amount, String status, String referenceNo,
                                  String verification, String receivedBy, LocalDateTime createdAt) {
        public static PaymentResponse from(Payment p) {
            return new PaymentResponse(p.getId(), p.getSale().getId(), p.getSale().getInvoiceNo(), p.getMethod(), p.getAmount(), p.getStatus(),
                    p.getReferenceNo(), p.getVerification(), p.getReceivedBy().getUsername(), p.getCreatedAt());
        }
    }

    public record SaleResponse(Long id, String invoiceNo, SaleStatus status, LocalDateTime createdAt, String branchName, Long customerId,
                               String customerName, String customerPhone, Long cashierId, String cashierName, String couponCode,
                               BigDecimal subtotal, BigDecimal discountTotal, BigDecimal taxTotal, BigDecimal grandTotal, BigDecimal amountPaid,
                               BigDecimal changeGiven, int loyaltyPointsEarned, int loyaltyPointsRedeemed, String voidReason,
                               List<ItemResponse> items, List<PaymentResponse> payments) {
        public static SaleResponse from(Sale s) {
            Customer c = s.getCustomer();
            return new SaleResponse(s.getId(), s.getInvoiceNo(), s.getStatus(), s.getCreatedAt(), s.getBranch().getName(),
                    c == null ? null : c.getId(), c == null ? "Guest" : c.getFullName(), c == null ? null : c.getPhone(),
                    s.getCashier().getId(), s.getCashier().getFullName(), s.getCoupon() == null ? null : s.getCoupon().getCode(),
                    s.getSubtotal(), s.getDiscountTotal(), s.getTaxTotal(), s.getGrandTotal(), s.getAmountPaid(), s.getChangeGiven(),
                    s.getLoyaltyPointsEarned(), s.getLoyaltyPointsRedeemed(), s.getVoidReason(),
                    s.getItems().stream().map(ItemResponse::from).toList(), s.getPayments().stream().map(PaymentResponse::from).toList());
        }
    }

    public record SaleSummary(Long id, String invoiceNo, LocalDateTime createdAt, String customerName, String cashierName, BigDecimal grandTotal,
                              SaleStatus status, String paymentMethods) {
        public static SaleSummary from(Sale s) {
            return new SaleSummary(s.getId(), s.getInvoiceNo(), s.getCreatedAt(), s.getCustomer() == null ? "Guest" : s.getCustomer().getFullName(),
                    s.getCashier().getFullName(), s.getGrandTotal(), s.getStatus(),
                    String.join(", ", s.getPayments().stream().map(p -> p.getMethod().name()).distinct().toList()));
        }
    }
}
