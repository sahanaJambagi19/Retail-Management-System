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

public interface InvoiceSequenceRepository extends JpaRepository<InvoiceSequence, Long> {
    boolean existsByBranchIdAndSeqYear(Long branchId, int year);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from InvoiceSequence s where s.branch.id = :b and s.seqYear = :y")
    Optional<InvoiceSequence> lockFor(@Param("b") Long branchId, @Param("y") int year);
    @Modifying
    @Query(value = "INSERT IGNORE INTO invoice_sequences (branch_id, seq_year, last_number) VALUES (:b, :y, 0)", nativeQuery = true)
    void ensureRow(@Param("b") Long branchId, @Param("y") int year);
}
