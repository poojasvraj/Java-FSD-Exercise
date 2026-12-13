package com.ridehailing.model.ride;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.VehicleType;

import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Objects;

/** What the customer asked for. Immutable; couponCode is null when no coupon was given. */
public record RideRequest(Customer customer, Location pickup, Location drop, VehicleType vehicleType,
                          int passengers, PaymentMethod paymentMethod, String couponCode, LocalDateTime requestedAt) {
    public RideRequest {
        Objects.requireNonNull(customer, "customer");
        Objects.requireNonNull(pickup, "pickup");
        Objects.requireNonNull(drop, "drop");
        Objects.requireNonNull(vehicleType, "vehicleType");
        Objects.requireNonNull(paymentMethod, "paymentMethod");
        Objects.requireNonNull(requestedAt, "requestedAt");
        if (passengers < 1) {
            throw new IllegalArgumentException("At least one passenger");
        }
        couponCode = couponCode == null || couponCode.isBlank() ? null : couponCode.trim().toUpperCase(Locale.ROOT);
    }

    public double tripKm() {
        return pickup.distanceTo(drop);
    }
}
