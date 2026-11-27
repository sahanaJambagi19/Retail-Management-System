package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "sale_items") @Getter @Setter @NoArgsConstructor
public class SaleItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "sale_id") private Sale sale;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "product_id") private Product product;
    @Column(nullable = false) private String productName;
    @Column(nullable = false) private String sku;
    private int quantity;
    private int returnedQuantity;
    @Column(nullable = false) private BigDecimal unitPrice;
    @Column(nullable = false) private BigDecimal unitCost;
    @Column(nullable = false) private BigDecimal discountAmount = BigDecimal.ZERO;
    @Column(nullable = false) private BigDecimal taxPercent;
    @Column(nullable = false) private BigDecimal taxAmount;
    @Column(nullable = false) private BigDecimal lineTotal;
}
