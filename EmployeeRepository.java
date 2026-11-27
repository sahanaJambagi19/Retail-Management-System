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

public interface EmployeeRepository extends JpaRepository<Employee, Long> {
    Optional<Employee> findByUserId(Long userId);
    boolean existsByEmployeeCode(String code);
    @Query("select e from Employee e join e.user u where lower(u.fullName) like :q or lower(u.username) like :q or lower(e.employeeCode) like :q or lower(u.email) like :q")
    Page<Employee> search(@Param("q") String q, Pageable pageable);
}
