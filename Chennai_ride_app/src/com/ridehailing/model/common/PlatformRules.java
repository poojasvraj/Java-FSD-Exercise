package com.ridehailing.model.common;

import java.math.BigDecimal;

/** Every number from the business rules in one place, so each rule has exactly one value. */
public final class PlatformRules {
    public static final int GST_PERCENT = 5;
    public static final int COMMISSION_PERCENT = 20;
    public static final int NIGHT_CHARGE_PERCENT = 20;

    public static final double MIN_TRIP_KM = 0.5;
    public static final double MAX_TRIP_KM = 60;
    public static final double PICKUP_RADIUS_KM = 1.0;
    public static final double MATCH_RADIUS_KM = 7.5;
    public static final int MAX_REJECTIONS = 3;

    public static final int ARRIVAL_RADIUS_METERS = 100;
    public static final int MAX_OTP_ATTEMPTS = 3;
    public static final int FREE_CANCEL_MINUTES = 2;
    public static final int NO_SHOW_WAIT_MINUTES = 5;
    public static final int FREE_WAITING_MINUTES = 3;
    public static final Money WAITING_CHARGE_PER_MINUTE = Money.of(1);

    public static final Money CASH_DUES_LIMIT = Money.of(500);
    public static final BigDecimal MAX_SURGE = new BigDecimal("2.0");

    private PlatformRules() {
    }
}
