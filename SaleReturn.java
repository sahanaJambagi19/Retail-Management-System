package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "sale_returns") @Getter @Setter @NoArgsConstructor
public class SaleReturn {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String returnNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "sale_id") private Sale sale;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "processed_by") private User processedBy;
    @Column(nullable = false) private String reason;
    @Column(nullable = false) private BigDecimal totalRefund;
    @OneToMany(mappedBy = "saleReturn", cascade = CascadeType.ALL) private List<ReturnItem> items = new ArrayList<>();
    @CreationTimestamp @Column(updatable = false) private LocalDateTime createdAt;
}
