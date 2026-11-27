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

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    @Query("select m from StockMovement m where m.createdAt >= :from and m.createdAt < :to and (:pid is null or m.product.id = :pid) "
         + "and (:type is null or m.movementType = :type)")
    Page<StockMovement> search(@Param("pid") Long productId, @Param("type") MovementType type,
                               @Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable pageable);
}
