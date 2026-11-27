package com.retailmanagement.controller;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.PartnerDto;
import com.retailmanagement.enums.EntityStatus;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.PartnerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class PartnerController {
    private final PartnerService service;

    // ----- suppliers -----
    @GetMapping("/api/suppliers") @PreAuthorize(Roles.STOCK)
    public PageResponse<PartnerDto.SupplierResponse> suppliers(@RequestParam(required = false) String q, @RequestParam(required = false) EntityStatus status,
                                                               @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.listSuppliers(q, status, page, size);
    }

    @GetMapping("/api/suppliers/{id}") @PreAuthorize(Roles.STOCK)
    public PartnerDto.SupplierResponse supplier(@PathVariable Long id) { return service.getSupplier(id); }

    @PostMapping("/api/suppliers") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public PartnerDto.SupplierResponse createSupplier(@Valid @RequestBody PartnerDto.SupplierRequest r) { return service.createSupplier(r); }

    @PutMapping("/api/suppliers/{id}") @PreAuthorize(Roles.ADMINS)
    public PartnerDto.SupplierResponse updateSupplier(@PathVariable Long id, @Valid @RequestBody PartnerDto.SupplierRequest r) { return service.updateSupplier(id, r); }

    @DeleteMapping("/api/suppliers/{id}") @PreAuthorize(Roles.ADMINS)
    public void deactivateSupplier(@PathVariable Long id) { service.deactivateSupplier(id); }

    // ----- customers -----
    @GetMapping("/api/customers") @PreAuthorize(Roles.SELLERS)
    public PageResponse<PartnerDto.CustomerResponse> customers(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
                                                               @RequestParam(defaultValue = "10") int size) {
        return service.listCustomers(q, page, size);
    }

    @GetMapping("/api/customers/{id}") @PreAuthorize(Roles.SELLERS)
    public PartnerDto.CustomerResponse customer(@PathVariable Long id) { return service.getCustomer(id); }

    @PostMapping("/api/customers") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.SELLERS)
    public PartnerDto.CustomerResponse createCustomer(@Valid @RequestBody PartnerDto.CustomerRequest r) { return service.createCustomer(r); }

    @PutMapping("/api/customers/{id}") @PreAuthorize(Roles.SELLERS)
    public PartnerDto.CustomerResponse updateCustomer(@PathVariable Long id, @Valid @RequestBody PartnerDto.CustomerRequest r) { return service.updateCustomer(id, r); }
}
