package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "payments") @Getter @Setter @NoArgsConstructor
public class Payment {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "sale_id") private Sale sale;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PaymentMethod method;
    @Column(nullable = false) private BigDecimal amount;
    @Column(nullable = false) private String status = "RECORDED";
    private String referenceNo;
    @Column(nullable = false) private String verification = "MANUAL_UNVERIFIED";
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "received_by") private User receivedBy;
    @CreationTimestamp @Column(updatable = false) private LocalDateTime createdAt;
}
