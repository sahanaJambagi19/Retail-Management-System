package com.retailmanagement.util;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Human-readable unique document numbers (uniqueness is also enforced by DB unique keys). */
public final class DocNumbers {
    private static final SecureRandom RND = new SecureRandom();
    private static final DateTimeFormatter F = DateTimeFormatter.ofPattern("yyMMddHHmmss");

    private DocNumbers() { }

    public static String next(String prefix) {
        return prefix + "-" + LocalDateTime.now().format(F) + String.format("%03d", RND.nextInt(1000));
    }
}
