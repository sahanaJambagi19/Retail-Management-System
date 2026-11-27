package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "customers") @Getter @Setter @NoArgsConstructor
public class Customer extends BaseEntity {
    @Column(nullable = false) private String fullName;
    private String email;
    private String phone;
    private int loyaltyPoints;
    @Column(nullable = false) private BigDecimal discountPercent = BigDecimal.ZERO;
    private boolean active = true;
}
