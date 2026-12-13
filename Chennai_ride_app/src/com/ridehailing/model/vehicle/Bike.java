package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

/** Two-wheeler for one passenger. final: nothing extends a Bike. */
public final class Bike extends Vehicle {
    private static final Money BASE = Money.of(15);
    private static final Money PER_KM = Money.of(5);
    private static final Money PER_MINUTE = Money.of("0.50");
    private static final Money MINIMUM = Money.of(25);

    public Bike(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public Bike(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override public VehicleType getType() { return VehicleType.BIKE; }
    @Override public Money baseFare() { return BASE; }
    @Override public Money perKmRate() { return PER_KM; }
    @Override public Money perMinuteRate() { return PER_MINUTE; }
    @Override public Money minimumFare() { return MINIMUM; }
    @Override public int seatCapacity() { return 1; }
    @Override public int averageSpeedKmph() { return 35; }
    @Override public int peakSpeedKmph() { return 28; }
}
