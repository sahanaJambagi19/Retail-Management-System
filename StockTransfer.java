package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "stock_transfers") @Getter @Setter @NoArgsConstructor
public class StockTransfer {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(nullable = false, unique = true) private String transferNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "from_branch_id") private Branch fromBranch;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "to_branch_id") private Branch toBranch;
    @Column(nullable = false) private String status = "COMPLETED";
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "created_by") private User createdBy;
    private String remarks;
    @OneToMany(mappedBy = "transfer", cascade = CascadeType.ALL, orphanRemoval = true) private List<StockTransferItem> items = new ArrayList<>();
    @CreationTimestamp @Column(updatable = false) private LocalDateTime createdAt;
}
