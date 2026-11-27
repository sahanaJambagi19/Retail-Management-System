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

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    @Query("select p from Payment p where p.createdAt >= :from and p.createdAt < :to and (:method is null or p.method = :method) and (:status is null or p.status = :status) "
         + "and lower(p.sale.invoiceNo) like :q")
    Page<Payment> search(@Param("q") String q, @Param("method") PaymentMethod method, @Param("status") String status,
                         @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable pageable);
}
