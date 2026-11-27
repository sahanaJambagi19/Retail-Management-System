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

public interface InventoryRepository extends JpaRepository<Inventory, Long> {
    boolean existsByProductIdAndBranchId(Long productId, Long branchId);
    Optional<Inventory> findByProductIdAndBranchId(Long productId, Long branchId);

    @Modifying
    @Query(value = "INSERT IGNORE INTO inventory (product_id, branch_id, quantity, version) VALUES (:p, :b, 0, 0)", nativeQuery = true)
    void ensureRow(@Param("p") Long productId, @Param("b") Long branchId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Inventory i where i.product.id = :p and i.branch.id = :b")
    Optional<Inventory> lockRow(@Param("p") Long productId, @Param("b") Long branchId);

    @Query("select i.product.id, sum(i.quantity) from Inventory i where i.product.id in :ids group by i.product.id")
    List<Object[]> totalsByProduct(@Param("ids") Collection<Long> ids);

    @Query("select i.product.id, i.quantity from Inventory i where i.branch.id = :b and i.product.id in :ids")
    List<Object[]> branchQuantities(@Param("b") Long branchId, @Param("ids") Collection<Long> ids);

    @Query(value = "select i from Inventory i join i.product p where i.branch.id = :b and p.status = com.retailmanagement.enums.EntityStatus.ACTIVE "
            + "and (lower(p.name) like :q or lower(p.sku) like :q) and (:low = false or i.quantity <= p.minStock)",
           countQuery = "select count(i) from Inventory i join i.product p where i.branch.id = :b and p.status = com.retailmanagement.enums.EntityStatus.ACTIVE "
            + "and (lower(p.name) like :q or lower(p.sku) like :q) and (:low = false or i.quantity <= p.minStock)")
    Page<Inventory> browse(@Param("b") Long branchId, @Param("q") String q, @Param("low") boolean lowOnly, Pageable pageable);
}
