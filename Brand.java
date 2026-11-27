package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "brands") @Getter @Setter @NoArgsConstructor
public class Brand extends BaseEntity {
    @Column(nullable = false, unique = true) private String name;
    private boolean active = true;
}
