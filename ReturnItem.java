package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "return_items") @Getter @Setter @NoArgsConstructor
public class ReturnItem {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "return_id") private SaleReturn saleReturn;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "sale_item_id") private SaleItem saleItem;
    private int quantity;
    @Column(nullable = false) private BigDecimal refundAmount;
    private boolean resellable;
}
