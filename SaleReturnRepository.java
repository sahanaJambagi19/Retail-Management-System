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

public interface SaleReturnRepository extends JpaRepository<SaleReturn, Long> {
    @Query("select r from SaleReturn r where lower(r.returnNo) like :q or lower(r.sale.invoiceNo) like :q")
    Page<SaleReturn> search(@Param("q") String q, Pageable pageable);
}
