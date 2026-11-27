package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "purchases") @Getter @Setter @NoArgsConstructor
public class Purchase extends BaseEntity {
    @Column(nullable = false, unique = true) private String purchaseNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "supplier_id") private Supplier supplier;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "branch_id") private Branch branch;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private PurchaseStatus status = PurchaseStatus.DRAFT;
    private BigDecimal subtotal = BigDecimal.ZERO;
    private BigDecimal taxTotal = BigDecimal.ZERO;
    private BigDecimal totalAmount = BigDecimal.ZERO;
    private BigDecimal amountPaid = BigDecimal.ZERO;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "approved_by") private User approvedBy;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "created_by") private User createdBy;
    private LocalDate expectedDate;
    private String remarks;
    @Version private Long version;
    @OneToMany(mappedBy = "purchase", cascade = CascadeType.ALL, orphanRemoval = true) private List<PurchaseItem> items = new ArrayList<>();
}
