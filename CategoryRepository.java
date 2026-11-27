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

public interface CategoryRepository extends JpaRepository<Category, Long> {
    boolean existsByNameIgnoreCase(String name);
    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);
    @Query("select c from Category c where lower(c.name) like :q order by c.name")
    List<Category> search(@Param("q") String q);
}
