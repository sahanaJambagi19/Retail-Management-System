package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "refunds") @Getter @Setter @NoArgsConstructor
public class Refund {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "return_id") private SaleReturn saleReturn;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "payment_id") private Payment payment;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PaymentMethod method;
    @Column(nullable = false) private BigDecimal amount;
    private String referenceNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "refunded_by") private User refundedBy;
    @CreationTimestamp @Column(updatable = false) private LocalDateTime createdAt;
}
