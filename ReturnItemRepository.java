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

public interface ReturnItemRepository extends JpaRepository<ReturnItem, Long> {
    @Query("select coalesce(sum(r.refundAmount),0) from ReturnItem r where r.saleItem.id = :id")
    BigDecimal sumRefunded(@Param("id") Long saleItemId);
}
