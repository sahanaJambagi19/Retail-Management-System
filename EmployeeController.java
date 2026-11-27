package com.retailmanagement.controller;

import com.retailmanagement.dto.EmployeeDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.security.Roles;
import com.retailmanagement.service.EmployeeService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/employees")
@RequiredArgsConstructor
public class EmployeeController {
    private final EmployeeService service;

    @GetMapping @PreAuthorize(Roles.MGMT)
    public PageResponse<EmployeeDto.Response> list(@RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return service.list(q, page, size);
    }

    @PostMapping @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.ADMINS)
    public EmployeeDto.Response create(@Valid @RequestBody EmployeeDto.Request r) { return service.create(r); }

    @PutMapping("/{id}") @PreAuthorize(Roles.ADMINS)
    public EmployeeDto.Response update(@PathVariable Long id, @Valid @RequestBody EmployeeDto.Request r) { return service.update(id, r); }

    @PutMapping("/{id}/enabled") @PreAuthorize(Roles.ADMINS)
    public void enabled(@PathVariable Long id, @RequestBody EmployeeDto.EnabledRequest r) { service.setEnabled(id, r.enabled()); }

    @PutMapping("/{id}/password") @PreAuthorize(Roles.ADMINS)
    public void password(@PathVariable Long id, @Valid @RequestBody EmployeeDto.PasswordRequest r) { service.resetPassword(id, r.newPassword()); }
}
