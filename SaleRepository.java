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

public interface SaleRepository extends JpaRepository<Sale, Long> {
    Optional<Sale> findByInvoiceNo(String invoiceNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Sale s where s.id = :id")
    Optional<Sale> lockById(@Param("id") Long id);

    @Query("select s from Sale s where s.createdAt >= :from and s.createdAt < :to and lower(s.invoiceNo) like :q "
         + "and (:cashier is null or s.cashier.id = :cashier) and (:status is null or s.status = :status) "
         + "and (:customer is null or s.customer.id = :customer) "
         + "and (:method is null or exists (select 1 from Payment p where p.sale = s and p.method = :method))")
    Page<Sale> search(@Param("q") String q, @Param("from") LocalDateTime from, @Param("to") LocalDateTime to,
                      @Param("cashier") Long cashierId, @Param("status") SaleStatus status,
                      @Param("customer") Long customerId, @Param("method") PaymentMethod method, Pageable pageable);

    @Query("select coalesce(sum(s.grandTotal),0), count(s) from Sale s where s.customer.id = :cid and s.status <> com.retailmanagement.enums.SaleStatus.VOIDED")
    List<Object[]> customerTotals(@Param("cid") Long customerId);

    @Query("select s.customer.id, coalesce(sum(s.grandTotal),0), count(s) from Sale s where s.customer.id in :ids and s.status <> com.retailmanagement.enums.SaleStatus.VOIDED group by s.customer.id")
    List<Object[]> totalsForCustomers(@Param("ids") Collection<Long> ids);
}
