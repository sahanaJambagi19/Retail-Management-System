package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @org.hibernate.annotations.Immutable @Table(name = "audit_logs") @Getter @Setter @NoArgsConstructor
public class AuditLog {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private Long userId;
    private String username;
    @Column(nullable = false) private String action;
    @Column(nullable = false) private String entityType;
    private String entityId;
    @Column(length = 1000) private String summary;
    private String ipAddress;
    @CreationTimestamp @Column(updatable = false) private LocalDateTime createdAt;
}
