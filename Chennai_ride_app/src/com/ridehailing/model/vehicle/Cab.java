package com.ridehailing.model.vehicle;

/** What every cab shares: speeds, air conditioning and luggage space. Vehicle -> Cab -> CabEconomy / CabPremium. */
public abstract class Cab extends Vehicle {

    protected Cab(String registrationNumber, String model) {
        super(registrationNumber, model);
    }

    protected Cab(String registrationNumber, String model, String colour) {
        super(registrationNumber, model, colour);
    }

    @Override
    public int averageSpeedKmph() {
        return 40;
    }

    @Override
    public final int peakSpeedKmph() {
        return 32;
    }

    public abstract int luggageCapacity();

    public final boolean hasAirConditioning() {
        return true;
    }

    @Override
    public String toString() {
        return super.toString() + ", AC, " + luggageCapacity() + " bags";
    }
}
