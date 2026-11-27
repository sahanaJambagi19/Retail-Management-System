package com.retailmanagement.dto;

import com.retailmanagement.entity.Employee;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.LocalDate;

public final class EmployeeDto {
    private EmployeeDto() { }

    public record Request(
            @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{3,50}$", message = "3-50 letters, digits, . _ -") String username,
            @NotBlank @Email @Size(max = 150) String email,
            String password,
            @NotBlank @Size(max = 120) String fullName,
            @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid phone number") String phone,
            @NotBlank String role,
            Long branchId,
            @Size(max = 80) String designation,
            LocalDate hireDate,
            @DecimalMin("0.00") BigDecimal salary) { }

    public record PasswordRequest(@NotBlank String newPassword) { }
    public record EnabledRequest(boolean enabled) { }

    public record Response(Long id, Long userId, String employeeCode, String username, String email, String fullName, String phone,
                           String role, Long branchId, String branchName, String designation, LocalDate hireDate,
                           BigDecimal salary, boolean enabled) {
        public static Response from(Employee e) {
            var u = e.getUser();
            return new Response(e.getId(), u.getId(), e.getEmployeeCode(), u.getUsername(), u.getEmail(), u.getFullName(), u.getPhone(),
                    u.roleNames().stream().findFirst().orElse(""), e.getBranch().getId(), e.getBranch().getName(),
                    e.getDesignation(), e.getHireDate(), e.getSalary(), u.isEnabled());
        }
    }
}
