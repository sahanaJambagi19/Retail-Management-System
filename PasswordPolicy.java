package com.retailmanagement.util;

import com.retailmanagement.exception.ApiException;

public final class PasswordPolicy {
    private PasswordPolicy() { }

    public static void check(String pw) {
        if (pw == null || pw.length() < 8 || pw.length() > 72 || !pw.matches(".*[A-Za-z].*") || !pw.matches(".*\\d.*"))
            throw ApiException.badRequest("WEAK_PASSWORD", "Password must be 8-72 characters and contain at least one letter and one digit");
    }
}
