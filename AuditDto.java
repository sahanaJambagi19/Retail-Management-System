package com.retailmanagement.dto;

import com.retailmanagement.entity.AuditLog;

import java.time.LocalDateTime;

public record AuditDto(Long id, String username, String action, String entityType, String entityId, String summary, String ipAddress, LocalDateTime createdAt) {
    public static AuditDto from(AuditLog a) {
        return new AuditDto(a.getId(), a.getUsername(), a.getAction(), a.getEntityType(), a.getEntityId(), a.getSummary(), a.getIpAddress(), a.getCreatedAt());
    }
}
