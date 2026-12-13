package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.util.Locale;
import java.util.Objects;

/** The price shown before booking (GST is added on the final receipt). captainEtaMinutes is NO_CAPTAIN when nobody is near. */
public record FareEstimate(VehicleType vehicleType, double distanceKm, long tripMinutes, BigDecimal surge,
                           Money fare, long captainEtaMinutes) {
    public static final long NO_CAPTAIN = -1;

    public FareEstimate {
        Objects.requireNonNull(vehicleType, "vehicleType");
        Objects.requireNonNull(surge, "surge");
        Objects.requireNonNull(fare, "fare");
    }

    public boolean hasCaptainNearby() {
        return captainEtaMinutes != NO_CAPTAIN;
    }

    public String toRow() {
        String eta = hasCaptainNearby() ? "captain " + captainEtaMinutes + " min away" : "no captain nearby";
        return String.format(Locale.ROOT, "%-12s %5.1f km %4d min   surge %sx %11s + GST   %s",
                vehicleType, distanceKm, tripMinutes, surge.toPlainString(), fare, eta);
    }
}
