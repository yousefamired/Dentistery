package com.dentistry.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.stream.Stream;

/**
 * The one rounding rule for money: 2 decimals, half up. Never use {@code double} for money:
 * 0.1 + 0.2 is not exactly 0.3 there. Working hours and quantities of supplies follow the same rule.
 */
public final class Money {

    public static final BigDecimal ZERO = new BigDecimal("0.00");
    public static final BigDecimal HUNDRED = new BigDecimal("100");

    private Money() {}

    public static BigDecimal round(BigDecimal amount) {
        return amount.setScale(2, RoundingMode.HALF_UP);
    }

    /** {@code percent} of {@code amount}, rounded. */
    public static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).divide(HUNDRED, 2, RoundingMode.HALF_UP);
    }

    public static BigDecimal sum(Stream<BigDecimal> amounts) {
        return round(amounts.reduce(BigDecimal.ZERO, BigDecimal::add));
    }
}
