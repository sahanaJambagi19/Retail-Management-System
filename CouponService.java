package com.retailmanagement.service;

import com.retailmanagement.dto.CouponDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.DiscountType;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.util.Money;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/** Coupon rules live here and are always enforced server-side (checkout calls validate() under a row lock). */
@Service
@RequiredArgsConstructor
public class CouponService {
    private final CouponRepository coupons;
    private final DiscountRepository discounts;
    private final CustomerRepository customers;
    private final CategoryRepository categories;
    private final ProductRepository products;
    private final AuditService audit;

    /** Throws INVALID_COUPON with a specific reason when the coupon cannot be used for this cart/customer right now. */
    public void validate(Coupon c, BigDecimal cartAmount, Customer customer, LocalDateTime now) {
        if (!c.isActive()) throw ApiException.badRequest("INVALID_COUPON", "This coupon is disabled");
        if (now.isBefore(c.getValidFrom())) throw ApiException.badRequest("INVALID_COUPON", "This coupon is not valid yet");
        if (now.isAfter(c.getValidUntil())) throw ApiException.badRequest("INVALID_COUPON", "This coupon has expired");
        if (c.getUsageLimit() != null && c.getUsedCount() >= c.getUsageLimit()) throw ApiException.badRequest("INVALID_COUPON", "This coupon has reached its usage limit");
        if (cartAmount.compareTo(c.getMinPurchase()) < 0) throw ApiException.badRequest("INVALID_COUPON", "Minimum purchase of " + c.getMinPurchase() + " required for this coupon");
        if (c.getCustomer() != null && (customer == null || !customer.getId().equals(c.getCustomer().getId())))
            throw ApiException.badRequest("INVALID_COUPON", "This coupon is reserved for a specific customer");
    }

    /** Discount amount for a coupon on a base amount, capped by maxDiscount and by the base itself. */
    public BigDecimal compute(Coupon c, BigDecimal base) {
        BigDecimal d = c.getDiscountType() == DiscountType.PERCENTAGE ? Money.pct(base, c.getDiscountValue()) : Money.round(c.getDiscountValue());
        if (c.getMaxDiscount() != null && d.compareTo(c.getMaxDiscount()) > 0) d = Money.round(c.getMaxDiscount());
        return d.min(base);
    }

    @Transactional(readOnly = true)
    public CouponDto.ValidateResponse preview(CouponDto.ValidateRequest r) {
        Coupon c = coupons.findByCodeIgnoreCase(r.code().trim()).orElseThrow(() -> ApiException.badRequest("INVALID_COUPON", "Coupon not found"));
        Customer cust = r.customerId() == null ? null : customers.findById(r.customerId()).orElse(null);
        validate(c, r.subtotal(), cust, LocalDateTime.now());
        return new CouponDto.ValidateResponse(c.getCode(), compute(c, r.subtotal()), c.getDescription());
    }

    private void apply(Coupon c, CouponDto.Request r) {
        if (!r.validUntil().isAfter(r.validFrom())) throw ApiException.badRequest("INVALID_DATES", "Expiry must be after the start date");
        if (r.discountType() == DiscountType.PERCENTAGE && r.discountValue().compareTo(BigDecimal.valueOf(100)) > 0)
            throw ApiException.badRequest("INVALID_VALUE", "Percentage discount cannot exceed 100");
        c.setCode(r.code().trim().toUpperCase()); c.setDescription(r.description()); c.setDiscountType(r.discountType());
        c.setDiscountValue(r.discountValue()); c.setMinPurchase(r.minPurchase() == null ? BigDecimal.ZERO : r.minPurchase());
        c.setMaxDiscount(r.maxDiscount()); c.setValidFrom(r.validFrom()); c.setValidUntil(r.validUntil()); c.setUsageLimit(r.usageLimit());
        c.setCustomer(r.customerId() == null ? null : customers.findById(r.customerId()).orElseThrow(() -> ApiException.badRequest("INVALID_CUSTOMER", "Customer not found")));
        if (r.active() != null) c.setActive(r.active());
    }

    @Transactional(readOnly = true)
    public PageResponse<CouponDto.Response> list(String q, int page, int size) {
        return PageResponse.of(coupons.search(PageUtil.like(q), PageUtil.of(page, size, "id,desc", Set.of("id", "code", "validUntil"), "id,desc")), CouponDto.Response::from);
    }

    @Transactional
    public CouponDto.Response create(CouponDto.Request r) {
        if (coupons.existsByCodeIgnoreCase(r.code().trim())) throw ApiException.conflict("DUPLICATE_COUPON", "Coupon code already exists");
        Coupon c = new Coupon(); apply(c, r); coupons.save(c);
        audit.log("COUPON_CREATED", "Coupon", c.getId(), c.getCode());
        return CouponDto.Response.from(c);
    }

    @Transactional
    public CouponDto.Response update(Long id, CouponDto.Request r) {
        Coupon c = coupons.findById(id).orElseThrow(() -> ApiException.notFound("Coupon"));
        if (coupons.existsByCodeIgnoreCaseAndIdNot(r.code().trim(), id)) throw ApiException.conflict("DUPLICATE_COUPON", "Coupon code already exists");
        apply(c, r);
        audit.log("COUPON_UPDATED", "Coupon", id, c.getCode());
        return CouponDto.Response.from(c);
    }

    @Transactional
    public CouponDto.Response setActive(Long id, boolean active) {
        Coupon c = coupons.findById(id).orElseThrow(() -> ApiException.notFound("Coupon"));
        c.setActive(active);
        audit.log(active ? "COUPON_ENABLED" : "COUPON_DISABLED", "Coupon", id, c.getCode());
        return CouponDto.Response.from(c);
    }

    // ----- discount campaigns (auto-applied at checkout) -----
    @Transactional(readOnly = true)
    public List<CouponDto.CampaignResponse> campaigns() { return discounts.findAll().stream().map(CouponDto.CampaignResponse::from).toList(); }

    private void applyCampaign(Discount d, CouponDto.CampaignRequest r) {
        if ((r.categoryId() == null) == (r.productId() == null)) throw ApiException.badRequest("INVALID_TARGET", "Choose either a category or a product");
        if (!r.validUntil().isAfter(r.validFrom())) throw ApiException.badRequest("INVALID_DATES", "End must be after the start");
        if (r.discountType() == DiscountType.PERCENTAGE && r.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) throw ApiException.badRequest("INVALID_VALUE", "Percentage cannot exceed 100");
        d.setName(r.name().trim()); d.setDiscountType(r.discountType()); d.setDiscountValue(r.discountValue());
        d.setCategory(r.categoryId() == null ? null : categories.findById(r.categoryId()).orElseThrow(() -> ApiException.badRequest("INVALID_CATEGORY", "Category not found")));
        d.setProduct(r.productId() == null ? null : products.findById(r.productId()).orElseThrow(() -> ApiException.badRequest("INVALID_PRODUCT", "Product not found")));
        d.setValidFrom(r.validFrom()); d.setValidUntil(r.validUntil());
        if (r.active() != null) d.setActive(r.active());
    }

    @Transactional
    public CouponDto.CampaignResponse createCampaign(CouponDto.CampaignRequest r) {
        Discount d = new Discount(); applyCampaign(d, r); discounts.save(d);
        audit.log("DISCOUNT_CREATED", "Discount", d.getId(), d.getName());
        return CouponDto.CampaignResponse.from(d);
    }

    @Transactional
    public CouponDto.CampaignResponse updateCampaign(Long id, CouponDto.CampaignRequest r) {
        Discount d = discounts.findById(id).orElseThrow(() -> ApiException.notFound("Discount"));
        applyCampaign(d, r);
        audit.log("DISCOUNT_UPDATED", "Discount", id, d.getName());
        return CouponDto.CampaignResponse.from(d);
    }
}
