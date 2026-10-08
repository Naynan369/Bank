package com.banksim.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Central monetary boundary: exact cents, never binary floating point or implicit rounding. */
public final class Money {
    public static final BigDecimal ZERO = new BigDecimal("0.00");
    private Money() {}
    public static BigDecimal nonNegative(BigDecimal amount) {
        if (amount == null || amount.signum() < 0)
            throw new IllegalArgumentException("Balance or amount cannot be negative.");
        try { return amount.setScale(2, RoundingMode.UNNECESSARY); }
        catch (ArithmeticException e) { throw new IllegalArgumentException("Use no more than two decimal places."); }
    }
    public static BigDecimal positive(BigDecimal amount) {
        BigDecimal value = nonNegative(amount);
        if (value.signum() == 0) throw new IllegalArgumentException("Amount must be greater than zero.");
        return value;
    }
}
