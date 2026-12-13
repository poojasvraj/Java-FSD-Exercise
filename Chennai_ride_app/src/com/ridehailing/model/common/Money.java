package com.ridehailing.model.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Objects;

/**
 * An amount of Indian Rupees. Immutable value object: always 2 decimals, rounded HALF_UP, never negative.
 * Every operation returns a new Money, so a fare can never be changed by accident.
 */
public final class Money implements Comparable<Money> {
    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private static final String RUPEE = "₹";
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final BigDecimal amount;

    private Money(BigDecimal value) {
        BigDecimal scaled = Objects.requireNonNull(value, "amount").setScale(2, RoundingMode.HALF_UP);
        if (scaled.signum() < 0) {
            throw new IllegalArgumentException("Money cannot be negative: " + scaled.toPlainString());
        }
        this.amount = scaled;
    }

    public static Money of(long rupees) {
        return new Money(BigDecimal.valueOf(rupees));
    }

    public static Money of(String rupees) {
        return new Money(new BigDecimal(rupees));
    }

    public static Money of(BigDecimal rupees) {
        return new Money(rupees);
    }

    public Money plus(Money other) {
        return new Money(amount.add(other.amount));
    }

    /** Throws IllegalArgumentException when the result would be negative: money never "disappears". */
    public Money minus(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    /** Rate x quantity (km, minutes, surge). The factor goes through its decimal string, so 10.1 stays 10.1. */
    public Money times(double factor) {
        return times(BigDecimal.valueOf(factor));
    }

    public Money times(BigDecimal factor) {
        return new Money(amount.multiply(factor));
    }

    public Money percent(int percent) {
        return new Money(amount.multiply(BigDecimal.valueOf(percent)).divide(HUNDRED, 2, RoundingMode.HALF_UP));
    }

    public boolean isGreaterThan(Money other) {
        return compareTo(other) > 0;
    }

    public boolean isLessThan(Money other) {
        return compareTo(other) < 0;
    }

    public Money max(Money other) {
        return isLessThan(other) ? other : this;
    }

    public Money min(Money other) {
        return isGreaterThan(other) ? other : this;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public BigDecimal amount() {
        return amount;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Money other && amount.equals(other.amount));
    }

    @Override
    public int hashCode() {
        return amount.hashCode();
    }

    /** ₹1,234.50 */
    @Override
    public String toString() {
        return RUPEE + new DecimalFormat("#,##0.00", DecimalFormatSymbols.getInstance(Locale.ENGLISH)).format(amount);
    }
}
