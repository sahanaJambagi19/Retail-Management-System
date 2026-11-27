package com.retailmanagement.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import com.retailmanagement.enums.*;

@Entity @Table(name = "suppliers") @Getter @Setter @NoArgsConstructor
public class Supplier extends BaseEntity {
    @Column(nullable = false) private String companyName;
    private String contactPerson;
    private String email;
    private String phone;
    private String address;
    private String gstNumber;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private EntityStatus status = EntityStatus.ACTIVE;
}
