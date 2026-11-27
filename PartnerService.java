package com.retailmanagement.service;

import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.dto.PartnerDto;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.EntityStatus;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

/** Suppliers and customers. */
@Service
@RequiredArgsConstructor
public class PartnerService {
    private final SupplierRepository suppliers;
    private final PurchaseRepository purchases;
    private final CustomerRepository customers;
    private final CustomerAddressRepository addresses;
    private final SaleRepository sales;
    private final AuditService audit;

    private static String nb(String s) { return s == null || s.isBlank() ? null : s.trim(); }

    // ---------- suppliers ----------
    private PartnerDto.SupplierResponse supplierDto(Supplier s) {
        List<Object[]> t = purchases.supplierTotals(s.getId());
        Object[] row = t.isEmpty() ? new Object[]{BigDecimal.ZERO, BigDecimal.ZERO} : t.get(0);
        return PartnerDto.SupplierResponse.from(s, (BigDecimal) row[0], (BigDecimal) row[1]);
    }

    @Transactional(readOnly = true)
    public PageResponse<PartnerDto.SupplierResponse> listSuppliers(String q, EntityStatus status, int page, int size) {
        Page<Supplier> p = suppliers.search(PageUtil.like(q), status, PageUtil.of(page, size, "companyName,asc", Set.of("companyName", "id"), "companyName,asc"));
        return PageResponse.of(p, this::supplierDto);
    }

    @Transactional(readOnly = true)
    public PartnerDto.SupplierResponse getSupplier(Long id) { return supplierDto(suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Supplier"))); }

    private void applySupplier(Supplier s, PartnerDto.SupplierRequest r) {
        s.setCompanyName(r.companyName().trim()); s.setContactPerson(nb(r.contactPerson())); s.setEmail(nb(r.email()));
        s.setPhone(nb(r.phone())); s.setAddress(nb(r.address()));
        s.setGstNumber(nb(r.gstNumber()) == null ? null : r.gstNumber().trim().toUpperCase());
        if (r.status() != null) s.setStatus(r.status());
    }

    @Transactional
    public PartnerDto.SupplierResponse createSupplier(PartnerDto.SupplierRequest r) {
        Supplier s = new Supplier(); applySupplier(s, r); suppliers.save(s);
        audit.log("SUPPLIER_CREATED", "Supplier", s.getId(), s.getCompanyName());
        return supplierDto(s);
    }

    @Transactional
    public PartnerDto.SupplierResponse updateSupplier(Long id, PartnerDto.SupplierRequest r) {
        Supplier s = suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Supplier"));
        applySupplier(s, r);
        audit.log("SUPPLIER_UPDATED", "Supplier", id, s.getCompanyName());
        return supplierDto(s);
    }

    @Transactional
    public void deactivateSupplier(Long id) {
        Supplier s = suppliers.findById(id).orElseThrow(() -> ApiException.notFound("Supplier"));
        s.setStatus(EntityStatus.INACTIVE);
        audit.log("SUPPLIER_DEACTIVATED", "Supplier", id, s.getCompanyName());
    }

    // ---------- customers ----------
    /** Batch-loads addresses and sale totals for a page of customers (no N+1). */
    private List<PartnerDto.CustomerResponse> customerDtos(List<Customer> list) {
        if (list.isEmpty()) return List.of();
        List<Long> ids = list.stream().map(Customer::getId).toList();
        Map<Long, String> addr = new HashMap<>();
        for (CustomerAddress a : addresses.findByCustomerIdIn(ids)) if (a.isDefaultAddress() || !addr.containsKey(a.getCustomer().getId())) addr.put(a.getCustomer().getId(), a.getLine1());
        Map<Long, Object[]> totals = new HashMap<>();
        for (Object[] r : sales.totalsForCustomers(ids)) totals.put((Long) r[0], r);
        return list.stream().map(c -> {
            Object[] t = totals.get(c.getId());
            return PartnerDto.CustomerResponse.from(c, addr.get(c.getId()), t == null ? BigDecimal.ZERO : (BigDecimal) t[1], t == null ? 0 : ((Number) t[2]).longValue());
        }).toList();
    }

    @Transactional(readOnly = true)
    public PageResponse<PartnerDto.CustomerResponse> listCustomers(String q, int page, int size) {
        Page<Customer> p = customers.search(PageUtil.like(q), PageUtil.of(page, size, "fullName,asc", Set.of("fullName", "loyaltyPoints", "createdAt", "id"), "fullName,asc"));
        return new PageResponse<>(customerDtos(p.getContent()), p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }

    @Transactional(readOnly = true)
    public PartnerDto.CustomerResponse getCustomer(Long id) {
        return customerDtos(List.of(customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer")))).get(0);
    }

    private void saveAddress(Customer c, String line) {
        if (line == null) return;
        CustomerAddress a = addresses.findFirstByCustomerIdOrderByDefaultAddressDescIdAsc(c.getId()).orElseGet(() -> {
            CustomerAddress n = new CustomerAddress(); n.setCustomer(c); n.setDefaultAddress(true); return n; });
        a.setLine1(line);
        addresses.save(a);
    }

    @Transactional
    public PartnerDto.CustomerResponse createCustomer(PartnerDto.CustomerRequest r) {
        String phone = nb(r.phone()), email = nb(r.email());
        if (phone != null && customers.existsByPhone(phone)) throw ApiException.conflict("DUPLICATE_PHONE", "A customer with this phone number already exists");
        if (email != null && customers.existsByEmailIgnoreCase(email)) throw ApiException.conflict("DUPLICATE_EMAIL", "A customer with this email already exists");
        Customer c = new Customer();
        c.setFullName(r.fullName().trim()); c.setPhone(phone); c.setEmail(email == null ? null : email.toLowerCase());
        if (SecurityUtil.current().hasAny("SUPER_ADMIN", "ADMIN") && r.discountPercent() != null) c.setDiscountPercent(r.discountPercent());
        customers.save(c);
        saveAddress(c, nb(r.address()));
        audit.log("CUSTOMER_CREATED", "Customer", c.getId(), c.getFullName());
        return getCustomer(c.getId());
    }

    @Transactional
    public PartnerDto.CustomerResponse updateCustomer(Long id, PartnerDto.CustomerRequest r) {
        Customer c = customers.findById(id).orElseThrow(() -> ApiException.notFound("Customer"));
        String phone = nb(r.phone()), email = nb(r.email());
        if (phone != null && customers.existsByPhoneAndIdNot(phone, id)) throw ApiException.conflict("DUPLICATE_PHONE", "A customer with this phone number already exists");
        if (email != null && customers.existsByEmailIgnoreCaseAndIdNot(email, id)) throw ApiException.conflict("DUPLICATE_EMAIL", "A customer with this email already exists");
        c.setFullName(r.fullName().trim()); c.setPhone(phone); c.setEmail(email == null ? null : email.toLowerCase());
        if (SecurityUtil.current().hasAny("SUPER_ADMIN", "ADMIN")) {   // discount rate and status are admin-only
            if (r.discountPercent() != null) c.setDiscountPercent(r.discountPercent());
            if (r.active() != null) c.setActive(r.active());
        }
        saveAddress(c, nb(r.address()));
        audit.log("CUSTOMER_UPDATED", "Customer", id, c.getFullName());
        return getCustomer(id);
    }
}
