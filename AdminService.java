package com.retailmanagement.service;

import com.retailmanagement.dto.AuditDto;
import com.retailmanagement.dto.PageResponse;
import com.retailmanagement.entity.Branch;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.AuditLogRepository;
import com.retailmanagement.repository.BranchRepository;
import com.retailmanagement.util.PageUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Settings, logo, branches and the (read-only) audit log. */
@Service
@RequiredArgsConstructor
public class AdminService {
    public record BranchRequest(@jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Pattern(regexp = "^[A-Za-z0-9]{2,20}$", message = "2-20 letters/digits") String code,
                                @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 120) String name,
                                @jakarta.validation.constraints.Size(max = 300) String address,
                                @jakarta.validation.constraints.Size(max = 20) String phone, Boolean active) { }

    private final SettingService settings;
    private final BranchRepository branches;
    private final AuditLogRepository audits;
    private final ProductService productService;
    private final AuditService audit;

    @Transactional
    public Map<String, String> updateSettings(Map<String, String> values) {
        settings.update(values);
        audit.log("SETTINGS_UPDATED", "Settings", null, String.join(",", values.keySet()));
        return settings.all();
    }

    @Transactional
    public Map<String, String> uploadLogo(MultipartFile file) {
        String name = productService.storeImage(file, "logo-" + java.util.UUID.randomUUID());
        settings.update(Map.of("store.logo", name));
        audit.log("LOGO_UPDATED", "Settings", null, name);
        return settings.all();
    }

    @Transactional(readOnly = true)
    public List<Branch> listBranches() { return branches.findAll(); }

    @Transactional
    public Branch saveBranch(Long id, BranchRequest r) {
        Branch b = id == null ? new Branch() : branches.findById(id).orElseThrow(() -> ApiException.notFound("Branch"));
        b.setCode(r.code().trim().toUpperCase()); b.setName(r.name().trim()); b.setAddress(r.address()); b.setPhone(r.phone());
        if (r.active() != null) b.setActive(r.active());
        branches.save(b);
        audit.log(id == null ? "BRANCH_CREATED" : "BRANCH_UPDATED", "Branch", b.getId(), b.getCode());
        return b;
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditDto> auditLogs(String q, String entityType, LocalDate from, LocalDate to, int page, int size) {
        return PageResponse.of(audits.search(PageUtil.like(q), entityType == null || entityType.isBlank() ? null : entityType, PageUtil.from(from), PageUtil.to(to),
                PageUtil.of(page, size, "id,desc", Set.of("id", "createdAt"), "id,desc")), AuditDto::from);
    }
}
