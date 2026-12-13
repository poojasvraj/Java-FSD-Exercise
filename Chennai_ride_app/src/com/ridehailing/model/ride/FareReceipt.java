package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

/**
 * The itemised bill, built on the actual distance and time. Immutable: it stores only the line items
 * and calculates trip fare, subtotal, GST and total from them, so the numbers can never disagree.
 */
public record FareReceipt(String rideId, VehicleType vehicleType, BigDecimal distanceKm, long tripMinutes,
                          Money baseFare, Money distanceCharge, Money timeCharge, Money minimumFareTopUp,
                          long waitingMinutes, Money waitingCharge, BigDecimal surge, Money surgeCharge,
                          Money nightCharge, String couponCode, Money couponDiscount,
                          List<OutstandingFee> previousFees) {

    public FareReceipt {
        Objects.requireNonNull(rideId, "rideId");
        Objects.requireNonNull(vehicleType, "vehicleType");
        Objects.requireNonNull(distanceKm, "distanceKm");
        Objects.requireNonNull(surge, "surge");
        for (Money m : new Money[]{baseFare, distanceCharge, timeCharge, minimumFareTopUp, waitingCharge,
                surgeCharge, nightCharge, couponDiscount}) {
            Objects.requireNonNull(m, "every line item needs an amount");
        }
        previousFees = List.copyOf(previousFees);
    }

    /** base + distance + time, topped up to the minimum fare. */
    public Money fareBeforeSurge() {
        return baseFare.plus(distanceCharge).plus(timeCharge).plus(minimumFareTopUp);
    }

    public Money tripFare() {
        return fareBeforeSurge().plus(waitingCharge).plus(surgeCharge).plus(nightCharge);
    }

    /** What this trip earns, after the coupon: the amount the ride captain and platform split. */
    public Money rideAmount() {
        return tripFare().minus(couponDiscount);
    }

    public Money previousFeesTotal() {
        return previousFees.stream().map(OutstandingFee::amount).reduce(Money.ZERO, Money::plus);
    }

    public Money subtotal() {
        return rideAmount().plus(previousFeesTotal());
    }

    public Money gst() {
        return subtotal().percent(PlatformRules.GST_PERCENT);
    }

    public Money total() {
        return subtotal().plus(gst());
    }

    public String toText() {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("  RECEIPT %s - %s, %s km, %d min%n", rideId, vehicleType, distanceKm.toPlainString(), tripMinutes));
        line(sb, "Base fare", baseFare);
        line(sb, "Distance " + distanceKm.toPlainString() + " km", distanceCharge);
        line(sb, "Time " + tripMinutes + " min", timeCharge);
        if (!minimumFareTopUp.isZero()) {
            line(sb, "Top-up to the minimum fare", minimumFareTopUp);
        }
        if (!waitingCharge.isZero()) {
            line(sb, "Waiting " + waitingMinutes + " min (first " + PlatformRules.FREE_WAITING_MINUTES + " free)", waitingCharge);
        }
        if (!surgeCharge.isZero()) {
            line(sb, "Surge " + surge.toPlainString() + "x", surgeCharge);
        }
        if (!nightCharge.isZero()) {
            line(sb, "Night charge " + PlatformRules.NIGHT_CHARGE_PERCENT + "%", nightCharge);
        }
        line(sb, "Trip fare", tripFare());
        if (!couponDiscount.isZero()) {
            line(sb, "Coupon " + couponCode, "- " + couponDiscount);
        }
        for (OutstandingFee fee : previousFees) {
            line(sb, "Previous fee: " + fee.rideId() + " " + fee.reason().getLabel(), fee.amount());
        }
        line(sb, "Subtotal", subtotal());
        line(sb, "GST " + PlatformRules.GST_PERCENT + "%", gst());
        line(sb, "TOTAL", total());
        return sb.toString();
    }

    private static void line(StringBuilder sb, String label, Object amount) {
        sb.append(String.format("    %-42s %12s%n", label, amount));
    }
}
