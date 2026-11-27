package com.retailmanagement.service;

import com.retailmanagement.dto.EmployeeDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.entity.*;
import com.retailmanagement.enums.RoleName;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.AuthUser;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.DocNumbers;
import com.retailmanagement.util.PageUtil;
import com.retailmanagement.util.PasswordPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class EmployeeService {
    private final EmployeeRepository employees;
    private final UserRepository users;
    private final RoleRepository roles;
    private final BranchRepository branches;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final AuditService audit;
    private final BranchResolver branchResolver;

    private static final Set<String> ADMIN_ASSIGNABLE = Set.of("MANAGER", "CASHIER", "INVENTORY_STAFF");

    /** SUPER_ADMIN may assign any role; ADMIN only operational roles and may not touch admin accounts. */
    private void assertCanAssign(AuthUser actor, String role) {
        try { RoleName.valueOf(role); } catch (IllegalArgumentException e) { throw ApiException.badRequest("INVALID_ROLE", "Unknown role"); }
        if (actor.has("SUPER_ADMIN")) return;
        if (!ADMIN_ASSIGNABLE.contains(role)) throw ApiException.forbidden("ROLE_NOT_ALLOWED", "Only a SUPER_ADMIN can assign the " + role + " role");
    }

    private void assertCanManage(AuthUser actor, User target) {
        if (actor.has("SUPER_ADMIN")) return;
        if (target.roleNames().contains("SUPER_ADMIN") || target.roleNames().contains("ADMIN"))
            throw ApiException.forbidden("ROLE_NOT_ALLOWED", "Only a SUPER_ADMIN can manage administrator accounts");
    }

    @Transactional(readOnly = true)
    public PageResponse<EmployeeDto.Response> list(String q, int page, int size) {
        Page<Employee> p = employees.search(PageUtil.like(q), PageUtil.of(page, size, "id,desc", Set.of("id"), "id,desc"));
        return PageResponse.of(p, EmployeeDto.Response::from);
    }

    @Transactional
    public EmployeeDto.Response create(EmployeeDto.Request r) {
        AuthUser actor = SecurityUtil.current();
        assertCanAssign(actor, r.role());
        PasswordPolicy.check(r.password());
        if (users.existsByUsernameIgnoreCase(r.username())) throw ApiException.conflict("DUPLICATE_USERNAME", "Username is already taken");
        if (users.existsByEmailIgnoreCase(r.email())) throw ApiException.conflict("DUPLICATE_EMAIL", "Email is already in use");
        Branch branch = r.branchId() == null ? branchResolver.resolve(actor) : branches.findById(r.branchId()).orElseThrow(() -> ApiException.notFound("Branch"));
        User u = new User();
        u.setUsername(r.username().trim()); u.setEmail(r.email().trim().toLowerCase()); u.setFullName(r.fullName().trim());
        u.setPhone(r.phone() == null || r.phone().isBlank() ? null : r.phone().trim());
        u.setPasswordHash(encoder.encode(r.password()));
        u.setBranch(branch);
        u.getRoles().add(roles.findByName(r.role()).orElseThrow(() -> ApiException.badRequest("INVALID_ROLE", "Role not configured")));
        users.save(u);
        Employee e = new Employee();
        e.setUser(u); e.setBranch(branch); e.setEmployeeCode(DocNumbers.next("EMP"));
        e.setDesignation(r.designation()); e.setHireDate(r.hireDate()); e.setSalary(r.salary());
        employees.save(e);
        audit.log("USER_CREATED", "User", u.getId(), "Created " + r.role() + " account '" + u.getUsername() + "'");
        return EmployeeDto.Response.from(e);
    }

    @Transactional
    public EmployeeDto.Response update(Long id, EmployeeDto.Request r) {
        AuthUser actor = SecurityUtil.current();
        Employee e = employees.findById(id).orElseThrow(() -> ApiException.notFound("Employee"));
        User u = e.getUser();
        assertCanManage(actor, u);
        assertCanAssign(actor, r.role());
        if (!u.getUsername().equalsIgnoreCase(r.username()) && users.existsByUsernameIgnoreCase(r.username()))
            throw ApiException.conflict("DUPLICATE_USERNAME", "Username is already taken");
        if (users.existsByEmailIgnoreCaseAndIdNot(r.email(), u.getId())) throw ApiException.conflict("DUPLICATE_EMAIL", "Email is already in use");
        String oldRole = u.roleNames().stream().findFirst().orElse("");
        if (u.getId().equals(actor.id()) && !oldRole.equals(r.role())) throw ApiException.badRequest("SELF_ROLE_CHANGE", "You cannot change your own role");
        u.setUsername(r.username().trim()); u.setEmail(r.email().trim().toLowerCase()); u.setFullName(r.fullName().trim());
        u.setPhone(r.phone() == null || r.phone().isBlank() ? null : r.phone().trim());
        if (r.branchId() != null) { Branch b = branches.findById(r.branchId()).orElseThrow(() -> ApiException.notFound("Branch")); u.setBranch(b); e.setBranch(b); }
        if (!oldRole.equals(r.role())) {
            u.getRoles().clear();
            u.getRoles().add(roles.findByName(r.role()).orElseThrow(() -> ApiException.badRequest("INVALID_ROLE", "Role not configured")));
            refreshTokens.revokeAllForUser(u.getId());
        }
        e.setDesignation(r.designation()); e.setHireDate(r.hireDate()); e.setSalary(r.salary());
        audit.log("USER_UPDATED", "User", u.getId(), "Updated '" + u.getUsername() + "' role " + oldRole + " -> " + r.role());
        return EmployeeDto.Response.from(e);
    }

    @Transactional
    public void setEnabled(Long id, boolean enabled) {
        AuthUser actor = SecurityUtil.current();
        Employee e = employees.findById(id).orElseThrow(() -> ApiException.notFound("Employee"));
        User u = e.getUser();
        assertCanManage(actor, u);
        if (u.getId().equals(actor.id()) && !enabled) throw ApiException.badRequest("SELF_DISABLE", "You cannot disable your own account");
        u.setEnabled(enabled); e.setActive(enabled);
        if (!enabled) refreshTokens.revokeAllForUser(u.getId());
        audit.log(enabled ? "USER_ENABLED" : "USER_DISABLED", "User", u.getId(), u.getUsername());
    }

    @Transactional
    public void resetPassword(Long id, String newPassword) {
        AuthUser actor = SecurityUtil.current();
        Employee e = employees.findById(id).orElseThrow(() -> ApiException.notFound("Employee"));
        assertCanManage(actor, e.getUser());
        PasswordPolicy.check(newPassword);
        e.getUser().setPasswordHash(encoder.encode(newPassword));
        e.getUser().setFailedLoginAttempts(0); e.getUser().setLockedUntil(null);
        refreshTokens.revokeAllForUser(e.getUser().getId());
        audit.log("PASSWORD_RESET_BY_ADMIN", "User", e.getUser().getId(), e.getUser().getUsername());
    }
}
