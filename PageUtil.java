package com.retailmanagement.util;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Set;

public final class PageUtil {
    private PageUtil() { }

    /** Builds a Pageable; sort is "field,dir" and is checked against a whitelist (prevents sorting by arbitrary/internal fields). */
    public static Pageable of(int page, int size, String sort, Set<String> allowed, String defaultSort) {
        String s = (sort == null || sort.isBlank()) ? defaultSort : sort;
        String[] parts = s.split(",");
        String field = allowed.contains(parts[0]) ? parts[0] : defaultSort.split(",")[0];
        Sort.Direction dir = parts.length > 1 && parts[1].equalsIgnoreCase("asc") ? Sort.Direction.ASC : Sort.Direction.DESC;
        if (parts.length == 1 && sort != null && !sort.isBlank()) dir = Sort.Direction.ASC;
        return PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), Sort.by(dir, field));
    }

    public static String like(String q) { return "%" + (q == null ? "" : q.trim().toLowerCase().replace("%", "").replace("_", "")) + "%"; }

    public static LocalDateTime from(LocalDate d) { return d == null ? LocalDateTime.of(1970, 1, 1, 0, 0) : d.atStartOfDay(); }

    public static LocalDateTime to(LocalDate d) { return d == null ? LocalDateTime.of(2999, 1, 1, 0, 0) : d.plusDays(1).atStartOfDay(); }
}
