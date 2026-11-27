package com.retailmanagement.dto;

import com.retailmanagement.entity.Customer;
import com.retailmanagement.entity.Supplier;
import com.retailmanagement.enums.EntityStatus;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public final class PartnerDto {
    private PartnerDto() { }

    public record SupplierRequest(@NotBlank @Size(max = 150) String companyName, @Size(max = 100) String contactPerson,
                                  @Email @Size(max = 150) String email,
                                  @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid phone number") String phone,
                                  @Size(max = 300) String address,
                                  @Pattern(regexp = "^$|^[0-9A-Za-z]{15}$", message = "GSTIN must be 15 alphanumeric characters") String gstNumber,
                                  EntityStatus status) { }

    public record SupplierResponse(Long id, String companyName, String contactPerson, String email, String phone, String address,
                                   String gstNumber, EntityStatus status, BigDecimal totalPurchased, BigDecimal totalPaid, BigDecimal outstanding) {
        public static SupplierResponse from(Supplier s, BigDecimal total, BigDecimal paid) {
            return new SupplierResponse(s.getId(), s.getCompanyName(), s.getContactPerson(), s.getEmail(), s.getPhone(), s.getAddress(),
                    s.getGstNumber(), s.getStatus(), total, paid, total.subtract(paid));
        }
    }

    public record CustomerRequest(@NotBlank @Size(max = 120) String fullName, @Email @Size(max = 150) String email,
                                  @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid phone number") String phone,
                                  @Size(max = 300) String address,
                                  @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal discountPercent, Boolean active) { }

    public record CustomerResponse(Long id, String fullName, String email, String phone, String address, int loyaltyPoints,
                                   BigDecimal discountPercent, BigDecimal totalPurchases, long orderCount, boolean active, LocalDateTime createdAt) {
        public static CustomerResponse from(Customer c, String address, BigDecimal total, long orders) {
            return new CustomerResponse(c.getId(), c.getFullName(), c.getEmail(), c.getPhone(), address, c.getLoyaltyPoints(),
                    c.getDiscountPercent(), total, orders, c.isActive(), c.getCreatedAt());
        }
    }
}
