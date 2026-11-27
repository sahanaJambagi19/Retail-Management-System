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

public interface DiscountRepository extends JpaRepository<Discount, Long> {
    @Query("select d from Discount d where d.active = true and d.validFrom <= :now and d.validUntil >= :now "
         + "and ((d.product is not null and d.product.id = :pid) or (d.category is not null and d.category.id = :cid))")
    List<Discount> findActiveFor(@Param("now") LocalDateTime now, @Param("pid") Long productId, @Param("cid") Long categoryId);
}
