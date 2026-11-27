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

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Purchase p where p.id = :id")
    Optional<Purchase> lockById(@Param("id") Long id);

    @Query("select p from Purchase p where lower(p.purchaseNo) like :q and (:status is null or p.status = :status) and (:sid is null or p.supplier.id = :sid) "
         + "and p.createdAt >= :from and p.createdAt < :to")
    Page<Purchase> search(@Param("q") String q, @Param("status") PurchaseStatus status, @Param("sid") Long supplierId,
                          @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable pageable);

    @Query("select coalesce(sum(p.totalAmount),0), coalesce(sum(p.amountPaid),0) from Purchase p where p.supplier.id = :sid and p.status <> com.retailmanagement.enums.PurchaseStatus.CANCELLED and p.status <> com.retailmanagement.enums.PurchaseStatus.DRAFT")
    List<Object[]> supplierTotals(@Param("sid") Long supplierId);
}
