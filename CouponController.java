package com.retailmanagement.controller;

import com.retailmanagement.dto.CouponDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.CouponService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class CouponController {
    private final CouponService service;

    @GetMapping("/api/coupons") @PreAuthorize(Roles.MGMT)
    public PageResponse<CouponDto.Response> list(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.list(q, page, size);
    }

    @PostMapping("/api/coupons") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public CouponDto.Response create(@Valid @RequestBody CouponDto.Request r) { return service.create(r); }

    @PutMapping("/api/coupons/{id}") @PreAuthorize(Roles.ADMINS)
    public CouponDto.Response update(@PathVariable Long id, @Valid @RequestBody CouponDto.Request r) { return service.update(id, r); }

    @PutMapping("/api/coupons/{id}/active") @PreAuthorize(Roles.ADMINS)
    public CouponDto.Response active(@PathVariable Long id, @RequestBody Map<String, Boolean> body) { return service.setActive(id, Boolean.TRUE.equals(body.get("active"))); }

    @PostMapping("/api/coupons/validate") @PreAuthorize(Roles.SELLERS)
    public CouponDto.ValidateResponse validate(@Valid @RequestBody CouponDto.ValidateRequest r) { return service.preview(r); }

    @GetMapping("/api/discounts") @PreAuthorize(Roles.MGMT)
    public List<CouponDto.CampaignResponse> campaigns() { return service.campaigns(); }

    @PostMapping("/api/discounts") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public CouponDto.CampaignResponse createCampaign(@Valid @RequestBody CouponDto.CampaignRequest r) { return service.createCampaign(r); }

    @PutMapping("/api/discounts/{id}") @PreAuthorize(Roles.ADMINS)
    public CouponDto.CampaignResponse updateCampaign(@PathVariable Long id, @Valid @RequestBody CouponDto.CampaignRequest r) { return service.updateCampaign(id, r); }
}
