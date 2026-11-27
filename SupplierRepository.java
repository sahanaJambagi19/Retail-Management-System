package com.retailmanagement.repository;

import com.retailmanagement.entity.*;
import com.retailmanagement.enums.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
    @Query("select s from Supplier s where (lower(s.companyName) like :q or lower(coalesce(s.contactPerson,'')) like :q or lower(coalesce(s.phone,'')) like :q) and (:status is null or s.status = :status)")
    Page<Supplier> search(@Param("q") String q, @Param("status") EntityStatus status, Pageable pageable);
    long countByStatus(EntityStatus status);
}
