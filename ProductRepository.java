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

public interface ProductRepository extends JpaRepository<Product, Long> {
    boolean existsBySkuIgnoreCase(String sku);
    boolean existsBySkuIgnoreCaseAndIdNot(String sku, Long id);
    boolean existsByBarcode(String barcode);
    boolean existsByBarcodeAndIdNot(String barcode, Long id);
    Optional<Product> findByBarcode(String barcode);
    Optional<Product> findBySkuIgnoreCase(String sku);
    long countByCategoryId(Long categoryId);
    long countByStatus(EntityStatus status);

    @Query("select p from Product p where (lower(p.name) like :q or lower(p.sku) like :q or lower(coalesce(p.barcode,'')) like :q) "
         + "and (:cat is null or p.category.id = :cat) and (:status is null or p.status = :status)")
    Page<Product> search(@Param("q") String q, @Param("cat") Long cat, @Param("status") EntityStatus status, Pageable pageable);

    @Modifying @Query("update Product p set p.category.id = :to where p.category.id = :from")
    int reassignCategory(@Param("from") Long from, @Param("to") Long to);

    @Query("select p from Product p where p.expiryDate is not null and p.expiryDate <= :limit and p.status = com.retailmanagement.enums.EntityStatus.ACTIVE order by p.expiryDate")
    List<Product> findExpiringBefore(@Param("limit") LocalDate limit);
}
