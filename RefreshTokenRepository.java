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

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {
    Optional<RefreshToken> findByTokenHash(String hash);
    @Modifying @Query("update RefreshToken t set t.revoked = true where t.familyId = :f and t.revoked = false")
    int revokeFamily(@Param("f") String familyId);
    @Modifying @Query("update RefreshToken t set t.revoked = true where t.user.id = :u and t.revoked = false")
    int revokeAllForUser(@Param("u") Long userId);
    @Modifying @Query("delete from RefreshToken t where t.expiresAt < :now")
    int deleteExpired(@Param("now") LocalDateTime now);
}
