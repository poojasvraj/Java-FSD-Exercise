package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

/** Three-wheeler auto rickshaw for up to three passengers. */
public final class Auto extends Vehicle {
    private static final Money BASE = Money.of(25);
    private static final Money PER_KM = Money.of(11);
    private static final Money PER_MINUTE = Money.of(1);
    private static final Money MINIMUM = Money.of(35);

    public Auto(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public Auto(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override public VehicleType getType() { return VehicleType.AUTO; }
    @Override public Money baseFare() { return BASE; }
    @Override public Money perKmRate() { return PER_KM; }
    @Override public Money perMinuteRate() { return PER_MINUTE; }
    @Override public Money minimumFare() { return MINIMUM; }
    @Override public int seatCapacity() { return 3; }
    @Override public int averageSpeedKmph() { return 30; }
    @Override public int peakSpeedKmph() { return 22; }
}
