package com.retailmanagement.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** All currency maths goes through here: 2 decimal places, HALF_UP. */
public final class Money {
    public static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private Money() { }

    public static BigDecimal round(BigDecimal v) { return v.setScale(2, RoundingMode.HALF_UP); }

    /** amount * percent / 100, rounded. */
    public static BigDecimal pct(BigDecimal amount, BigDecimal percent) {
        return round(amount.multiply(percent).divide(HUNDRED, 6, RoundingMode.HALF_UP));
    }

    public static BigDecimal nz(BigDecimal v) { return v == null ? ZERO : v; }
}
