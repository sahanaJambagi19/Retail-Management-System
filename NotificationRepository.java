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

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    boolean existsByDedupeKeyAndResolvedFalse(String key);
    @Modifying @Query("update Notification n set n.resolved = true where n.dedupeKey = :k and n.resolved = false")
    int resolve(@Param("k") String key);
}
