package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Surge, estimates and the final receipt. */
public class FareService {
    private static final Map<String, Money> COUPONS = Map.of("FIRSTRIDE", Money.of(50));
    private static final Money COUPON_MIN_TRIP_FARE = Money.of(100);
    private static final BigDecimal PEAK_SURGE = new BigDecimal("0.1");
    private static final BigDecimal HOTSPOT_SURGE = new BigDecimal("0.3");
    private static final BigDecimal NO_SUPPLY_SURGE = new BigDecimal("0.5");
    private static final BigDecimal DEMAND_SURGE = new BigDecimal("0.25");

    /** One reference vehicle per type: the rate card lives in the Vehicle classes, so estimates price through them too. */
    private final Map<VehicleType, Vehicle> rateCard = new EnumMap<>(VehicleType.class);

    public FareService() {
        rateCard.put(VehicleType.BIKE, new Bike("TN-00-RC-0001", "Rate card"));
        rateCard.put(VehicleType.AUTO, new Auto("TN-00-RC-0002", "Rate card"));
        rateCard.put(VehicleType.CAB_ECONOMY, new CabEconomy("TN-00-RC-0003", "Rate card"));
        rateCard.put(VehicleType.CAB_PREMIUM, new CabPremium("TN-00-RC-0004", "Rate card"));
    }

    public boolean isKnownCoupon(String code) {
        return code != null && COUPONS.containsKey(code.toUpperCase(Locale.ROOT));
    }

    public static boolean isNight(LocalDateTime time) {
        int hour = time.getHour();
        return hour >= 23 || hour < 5;
    }

    /** Peak / congestion-aware driving time between two points for this vehicle. */
    public static long travelMinutes(Vehicle vehicle, Location from, Location to, LocalDateTime at) {
        return vehicle.travelMinutes(from.distanceTo(to), ServiceArea.isPeakHour(at),
                ServiceArea.isCongested(from) || ServiceArea.isCongested(to));
    }

    /**
     * 1.0, +0.1 at peak (+0.3 more at a hotspot), +0.5 with no free captain, or +0.25 x (demand - supply) / supply
     * when demand is higher. Rounded to 1 decimal HALF_UP, capped at 2.0.
     */
    public BigDecimal surge(boolean peakHour, boolean hotspot, int openRequestsNearby, int freeCaptainsNearby) {
        BigDecimal surge = BigDecimal.ONE;
        if (peakHour) {
            surge = surge.add(PEAK_SURGE);
            if (hotspot) {
                surge = surge.add(HOTSPOT_SURGE);
            }
        }
        int demand = openRequestsNearby + 1;
        int supply = freeCaptainsNearby;
        if (supply == 0) {
            surge = surge.add(NO_SUPPLY_SURGE);
        } else if (demand > supply) {
            surge = surge.add(DEMAND_SURGE.multiply(BigDecimal.valueOf(demand - supply))
                    .divide(BigDecimal.valueOf(supply), 4, RoundingMode.HALF_UP));
        }
        return surge.setScale(1, RoundingMode.HALF_UP).min(PlatformRules.MAX_SURGE);
    }

    public FareEstimate estimate(VehicleType type, Location pickup, Location drop, LocalDateTime at,
                                 BigDecimal surge, long captainEtaMinutes) {
        Vehicle vehicle = rateCard.get(type);
        double km = roundKm(pickup.distanceTo(drop)).doubleValue();
        long minutes = travelMinutes(vehicle, pickup, drop, at);
        Money fare = vehicle.calculateBaseFare(km, minutes);
        Money surgeCharge = fare.times(surge.subtract(BigDecimal.ONE));
        Money night = isNight(at) ? fare.plus(surgeCharge).percent(PlatformRules.NIGHT_CHARGE_PERCENT) : Money.ZERO;
        return new FareEstimate(type, km, minutes, surge, fare.plus(surgeCharge).plus(night), captainEtaMinutes);
    }

    /** The final bill for a finished ride, including the customer's unpaid fees from earlier rides. */
    public FareReceipt receiptFor(Ride ride) {
        return receipt(ride.getId(), ride.getCaptain().getVehicle(), ride.actualDistanceKm(), ride.tripMinutes(),
                ride.waitingMinutes(), ride.getSurge(), isNight(ride.getStartedAt()),
                ride.getRequest().couponCode(), ride.getCustomer().getOutstandingFees());
    }

    /** Pure calculation, used by receiptFor() and directly by the worked examples in SelfCheck. */
    public FareReceipt receipt(String rideId, Vehicle vehicle, double distanceKm, long tripMinutes, long waitingMinutes,
                               BigDecimal surge, boolean night, String couponCode, List<OutstandingFee> previousFees) {
        BigDecimal km = roundKm(distanceKm);
        Money base = vehicle.baseFare();
        Money distance = vehicle.perKmRate().times(km);
        Money time = vehicle.perMinuteRate().times(BigDecimal.valueOf(tripMinutes));
        Money fare = vehicle.calculateBaseFare(km.doubleValue(), tripMinutes);
        Money topUp = fare.minus(base.plus(distance).plus(time));

        long chargeableWait = Math.max(0, waitingMinutes - PlatformRules.FREE_WAITING_MINUTES);
        Money waiting = PlatformRules.WAITING_CHARGE_PER_MINUTE.times(BigDecimal.valueOf(chargeableWait));
        Money surgeCharge = fare.times(surge.subtract(BigDecimal.ONE));
        Money nightCharge = night ? fare.plus(surgeCharge).percent(PlatformRules.NIGHT_CHARGE_PERCENT) : Money.ZERO;
        Money tripFare = fare.plus(waiting).plus(surgeCharge).plus(nightCharge);
        Money discount = couponDiscount(couponCode, tripFare, vehicle.minimumFare());

        return new FareReceipt(rideId, vehicle.getType(), km, tripMinutes, base, distance, time, topUp,
                waitingMinutes, waiting, surge, surgeCharge, nightCharge, couponCode, discount, previousFees);
    }

    /** FIRSTRIDE: Rs 50 off a trip fare of at least Rs 100, never taking it below the vehicle's minimum fare. */
    private Money couponDiscount(String code, Money tripFare, Money minimumFare) {
        if (!isKnownCoupon(code) || tripFare.isLessThan(COUPON_MIN_TRIP_FARE) || !tripFare.isGreaterThan(minimumFare)) {
            return Money.ZERO;
        }
        return COUPONS.get(code.toUpperCase(Locale.ROOT)).min(tripFare.minus(minimumFare));
    }

    private static BigDecimal roundKm(double km) {
        return BigDecimal.valueOf(km).setScale(2, RoundingMode.HALF_UP);
    }
}
