package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

/** Four-seater sedan or hatchback. */
public final class CabEconomy extends Cab {
    private static final Money BASE = Money.of(50);
    private static final Money PER_KM = Money.of(14);
    private static final Money PER_MINUTE = Money.of("1.50");
    private static final Money MINIMUM = Money.of(80);

    public CabEconomy(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    public CabEconomy(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override public VehicleType getType() { return VehicleType.CAB_ECONOMY; }
    @Override public Money baseFare() { return BASE; }
    @Override public Money perKmRate() { return PER_KM; }
    @Override public Money perMinuteRate() { return PER_MINUTE; }
    @Override public Money minimumFare() { return MINIMUM; }
    @Override public int seatCapacity() { return 4; }
    @Override public int luggageCapacity() { return 2; }
}
