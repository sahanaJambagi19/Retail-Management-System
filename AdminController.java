package com.retailmanagement.controller;

import com.retailmanagement.dto.*;
import com.retailmanagement.entity.Branch;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.security.Roles;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.service.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.*;

/** Dashboard, reports, notifications, audit log, settings and branches. */
@RestController
@RequiredArgsConstructor
public class AdminController {
    private final DashboardService dashboard;
    private final ReportService reports;
    private final ExportService export;
    private final NotificationService notifications;
    private final AdminService admin;
    private final SettingService settings;

    @GetMapping("/api/dashboard") @PreAuthorize(Roles.MGMT)
    public Map<String, Object> dashboard() { return dashboard.dashboard(); }

    // ----- reports -----
    @GetMapping("/api/reports/summary") @PreAuthorize(Roles.MGMT)
    public Map<String, Object> summary(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return reports.summary(from, to);
    }

    @GetMapping("/api/reports/{type}") @PreAuthorize(Roles.MGMT)
    public ResponseEntity<?> report(@PathVariable String type, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                    @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                    @RequestParam(required = false) String groupBy, @RequestParam(defaultValue = "json") String format) {
        ReportTable t = reports.run(type, from, to, groupBy);
        String base = "report-" + type + "-" + LocalDate.now();
        return switch (format) {
            case "csv" -> ResponseEntity.ok().contentType(new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + base + ".csv").body(export.csv(t));
            case "xlsx" -> ResponseEntity.ok().contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + base + ".xlsx").body(export.xlsx(t));
            case "json" -> ResponseEntity.ok(t);
            default -> throw ApiException.badRequest("INVALID_FORMAT", "format must be json, csv or xlsx");
        };
    }

    // ----- notifications -----
    @GetMapping("/api/notifications")
    public Map<String, Object> notifications(@RequestParam(defaultValue = "false") boolean unreadOnly, @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "15") int size) {
        return notifications.list(SecurityUtil.current(), unreadOnly, page, size);
    }

    @GetMapping("/api/notifications/unread-count")
    public Map<String, Long> unread() { return Map.of("count", notifications.unreadCount(SecurityUtil.current())); }

    @PutMapping("/api/notifications/{id}/read")
    public void read(@PathVariable Long id) { notifications.markRead(SecurityUtil.current(), id); }

    @PutMapping("/api/notifications/read-all")
    public void readAll() { notifications.markAllRead(SecurityUtil.current()); }

    // ----- audit (read-only: no write endpoints exist) -----
    @GetMapping("/api/audit-logs") @PreAuthorize(Roles.ADMINS)
    public PageResponse<AuditDto> audit(@RequestParam(required = false) String q, @RequestParam(required = false) String entityType,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                        @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return admin.auditLogs(q, entityType, from, to, page, size);
    }

    // ----- settings / branches -----
    @GetMapping("/api/settings") public Map<String, String> settings() { return settings.all(); }

    @PutMapping("/api/settings") @PreAuthorize(Roles.SUPER)
    public Map<String, String> updateSettings(@RequestBody Map<String, String> values) { return admin.updateSettings(values); }

    @PostMapping(value = "/api/settings/logo", consumes = "multipart/form-data") @PreAuthorize(Roles.SUPER)
    public Map<String, String> logo(@RequestParam("file") MultipartFile file) { return admin.uploadLogo(file); }

    @GetMapping("/api/branches")
    public List<Map<String, Object>> branches() {
        return admin.listBranches().stream().map(b -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", b.getId()); m.put("code", b.getCode()); m.put("name", b.getName()); m.put("address", b.getAddress()); m.put("phone", b.getPhone()); m.put("active", b.isActive());
            return m;
        }).toList();
    }

    @PostMapping("/api/branches") @ResponseStatus(HttpStatus.CREATED) @PreAuthorize(Roles.SUPER)
    public Long createBranch(@Valid @RequestBody AdminService.BranchRequest r) { return admin.saveBranch(null, r).getId(); }

    @PutMapping("/api/branches/{id}") @PreAuthorize(Roles.SUPER)
    public Long updateBranch(@PathVariable Long id, @Valid @RequestBody AdminService.BranchRequest r) { return admin.saveBranch(id, r).getId(); }
}
