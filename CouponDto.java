package com.retailmanagement.dto;

import com.retailmanagement.entity.Coupon;
import com.retailmanagement.entity.Discount;
import com.retailmanagement.enums.DiscountType;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class CouponDto {
    private CouponDto() { }

    public record Request(@NotBlank @Pattern(regexp = "^[A-Za-z0-9_-]{3,40}$", message = "3-40 letters, digits, - or _") String code,
                          @Size(max = 200) String description, @NotNull DiscountType discountType,
                          @NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal discountValue,
                          @DecimalMin("0.00") BigDecimal minPurchase, @DecimalMin("0.00") BigDecimal maxDiscount,
                          @NotNull LocalDateTime validFrom, @NotNull LocalDateTime validUntil,
                          @Min(1) Integer usageLimit, Long customerId, Boolean active) { }

    public record Response(Long id, String code, String description, DiscountType discountType, BigDecimal discountValue, BigDecimal minPurchase,
                           BigDecimal maxDiscount, LocalDateTime validFrom, LocalDateTime validUntil, Integer usageLimit, int usedCount,
                           Long customerId, String customerName, boolean active, String state) {
        public static Response from(Coupon c) {
            LocalDateTime n = LocalDateTime.now();
            String st = !c.isActive() ? "DISABLED" : n.isBefore(c.getValidFrom()) ? "SCHEDULED" : n.isAfter(c.getValidUntil()) ? "EXPIRED"
                    : c.getUsageLimit() != null && c.getUsedCount() >= c.getUsageLimit() ? "EXHAUSTED" : "ACTIVE";
            return new Response(c.getId(), c.getCode(), c.getDescription(), c.getDiscountType(), c.getDiscountValue(), c.getMinPurchase(), c.getMaxDiscount(),
                    c.getValidFrom(), c.getValidUntil(), c.getUsageLimit(), c.getUsedCount(), c.getCustomer() == null ? null : c.getCustomer().getId(),
                    c.getCustomer() == null ? null : c.getCustomer().getFullName(), c.isActive(), st);
        }
    }

    public record ValidateRequest(@NotBlank String code, @NotNull @DecimalMin("0.00") BigDecimal subtotal, Long customerId) { }
    public record ValidateResponse(String code, BigDecimal discount, String description) { }

    public record CampaignRequest(@NotBlank @Size(max = 120) String name, @NotNull DiscountType discountType,
                                  @NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal discountValue,
                                  Long categoryId, Long productId, @NotNull LocalDateTime validFrom, @NotNull LocalDateTime validUntil, Boolean active) { }

    public record CampaignResponse(Long id, String name, DiscountType discountType, BigDecimal discountValue, Long categoryId, String categoryName,
                                   Long productId, String productName, LocalDateTime validFrom, LocalDateTime validUntil, boolean active) {
        public static CampaignResponse from(Discount d) {
            return new CampaignResponse(d.getId(), d.getName(), d.getDiscountType(), d.getDiscountValue(),
                    d.getCategory() == null ? null : d.getCategory().getId(), d.getCategory() == null ? null : d.getCategory().getName(),
                    d.getProduct() == null ? null : d.getProduct().getId(), d.getProduct() == null ? null : d.getProduct().getName(),
                    d.getValidFrom(), d.getValidUntil(), d.isActive());
        }
    }
}
