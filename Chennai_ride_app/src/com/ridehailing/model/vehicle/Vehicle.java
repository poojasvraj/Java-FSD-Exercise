package com.ridehailing.model.vehicle;

import com.ridehailing.model.common.Money;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.regex.Pattern;

/**
 * Every vehicle on the platform. Subclasses supply the rate card; the fare formula itself is written
 * once here (calculateBaseFare) and is final, so no vehicle can price a trip differently.
 */
public abstract class Vehicle {
    private static final Pattern TN_PLATE = Pattern.compile("TN-\\d{2}-[A-Z]{1,2}-\\d{4}");
    private static final BigDecimal CONGESTION_FACTOR = new BigDecimal("0.6");

    private final String registrationNumber;
    private final String model;
    private final String colour;

    protected Vehicle(String registrationNumber, String model) {
        this(registrationNumber, model, "White");
    }

    protected Vehicle(String registrationNumber, String model, String colour) {
        if (registrationNumber == null || !TN_PLATE.matcher(registrationNumber).matches()) {
            throw new IllegalArgumentException("Not a Tamil Nadu number plate (TN-09-AB-1234): " + registrationNumber);
        }
        if (model == null || model.isBlank() || colour == null || colour.isBlank()) {
            throw new IllegalArgumentException("Model and colour are required");
        }
        this.registrationNumber = registrationNumber;
        this.model = model;
        this.colour = colour;
    }

    public abstract VehicleType getType();

    public abstract Money baseFare();

    public abstract Money perKmRate();

    public abstract Money perMinuteRate();

    public abstract Money minimumFare();

    public abstract int seatCapacity();

    public abstract int averageSpeedKmph();

    public abstract int peakSpeedKmph();

    /** baseFare + perKmRate x km + perMinuteRate x minutes, never below minimumFare. Calls the overridden rates. */
    public final Money calculateBaseFare(double distanceKm, long minutes) {
        if (distanceKm < 0 || minutes < 0) {
            throw new IllegalArgumentException("Distance and time cannot be negative");
        }
        Money metered = baseFare()
                .plus(perKmRate().times(distanceKm))
                .plus(perMinuteRate().times(BigDecimal.valueOf(minutes)));
        return metered.max(minimumFare());
    }

    /** Peak speed in peak hours; 60% of that in a congested zone at peak. Rounded up, at least 1 minute. */
    public final long travelMinutes(double km, boolean peakHour, boolean congestedZone) {
        if (km < 0) {
            throw new IllegalArgumentException("Distance cannot be negative");
        }
        BigDecimal speed = BigDecimal.valueOf(peakHour ? peakSpeedKmph() : averageSpeedKmph());
        if (peakHour && congestedZone) {
            speed = speed.multiply(CONGESTION_FACTOR);
        }
        long minutes = BigDecimal.valueOf(km).multiply(BigDecimal.valueOf(60))
                .divide(speed, 0, RoundingMode.CEILING).longValue();
        return Math.max(1, minutes);
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public String getModel() {
        return model;
    }

    public String getColour() {
        return colour;
    }

    @Override
    public final boolean equals(Object o) {
        return this == o || (o instanceof Vehicle other && registrationNumber.equals(other.registrationNumber));
    }

    @Override
    public final int hashCode() {
        return registrationNumber.hashCode();
    }

    @Override
    public String toString() {
        return getType() + " " + model + " (" + colour + ", " + registrationNumber + ")";
    }
}
