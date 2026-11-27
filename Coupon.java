package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "coupons") @Getter @Setter @NoArgsConstructor
public class Coupon extends BaseEntity {
    @Column(nullable = false, unique = true) private String code;
    private String description;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private DiscountType discountType;
    @Column(nullable = false) private BigDecimal discountValue;
    @Column(nullable = false) private BigDecimal minPurchase = BigDecimal.ZERO;
    private BigDecimal maxDiscount;
    @Column(nullable = false) private LocalDateTime validFrom;
    @Column(nullable = false) private LocalDateTime validUntil;
    private Integer usageLimit;
    private int usedCount;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "customer_id") private Customer customer;
    private boolean active = true;
    @Version private Long version;
}
