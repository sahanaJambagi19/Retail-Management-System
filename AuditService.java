package com.retailmanagement.service;

import com.retailmanagement.entity.AuditLog;
import com.retailmanagement.repository.AuditLogRepository;
import com.retailmanagement.security.AuthUser;
import com.retailmanagement.security.SecurityUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** Append-only audit trail. Written in the caller's transaction so it commits or rolls back with the business change. */
@Service
@RequiredArgsConstructor
public class AuditService {
    private final AuditLogRepository repo;

    @Transactional
    public void log(String action, String entityType, Object entityId, String summary) {
        AuthUser u = SecurityUtil.currentOrNull();
        logAs(u == null ? null : u.id(), u == null ? null : u.username(), action, entityType, entityId, summary);
    }

    @Transactional
    public void logAs(Long userId, String username, String action, String entityType, Object entityId, String summary) {
        AuditLog a = new AuditLog();
        a.setUserId(userId);
        a.setUsername(username);
        a.setAction(action);
        a.setEntityType(entityType);
        a.setEntityId(entityId == null ? null : String.valueOf(entityId));
        a.setSummary(summary != null && summary.length() > 1000 ? summary.substring(0, 1000) : summary);
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra) a.setIpAddress(sra.getRequest().getRemoteAddr());
        repo.save(a);
    }
}
