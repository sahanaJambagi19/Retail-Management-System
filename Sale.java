package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "sales") @Getter @Setter @NoArgsConstructor
public class Sale extends BaseEntity {
    @Column(nullable = false, unique = true) private String invoiceNo;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "branch_id") private Branch branch;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "customer_id") private Customer customer;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "cashier_id") private User cashier;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "coupon_id") private Coupon coupon;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private SaleStatus status = SaleStatus.COMPLETED;
    @Column(nullable = false) private BigDecimal subtotal;
    @Column(nullable = false) private BigDecimal discountTotal = BigDecimal.ZERO;
    @Column(nullable = false) private BigDecimal taxTotal;
    @Column(nullable = false) private BigDecimal grandTotal;
    @Column(nullable = false) private BigDecimal amountPaid;
    @Column(nullable = false) private BigDecimal changeGiven = BigDecimal.ZERO;
    private int loyaltyPointsEarned;
    private int loyaltyPointsRedeemed;
    private String voidReason;
    @Version private Long version;
    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL) private List<SaleItem> items = new ArrayList<>();
    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL) private List<Payment> payments = new ArrayList<>();
}
