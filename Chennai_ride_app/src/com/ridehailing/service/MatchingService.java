package com.ridehailing.service;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.CaptainStatus;
import com.ridehailing.time.SimulatedClock;

import java.time.LocalDateTime;
import java.util.List;

/** Finds the nearest eligible captain and offers them the ride. */
public class MatchingService {
    private final CaptainService captainService;
    private final SimulatedClock clock;

    public MatchingService(CaptainService captainService, SimulatedClock clock) {
        this.captainService = captainService;
        this.clock = clock;
    }

    /** null when the captain may be offered this ride, otherwise a reason a person can read. */
    public String ineligibilityReason(Captain captain, Ride ride, LocalDateTime now) {
        if (captain.getStatus() == CaptainStatus.KYC_PENDING) {
            return "KYC pending";
        }
        if (captain.getStatus() == CaptainStatus.OFFLINE) {
            return "offline";
        }
        if (!captain.getStatus().canReceiveOffers()) {
            return "on ride " + captain.getCurrentRideId();
        }
        if (!captain.isFreeBefore(now)) {
            return "busy until " + SimulatedClock.format(captain.getFreeSince());
        }
        if (captain.getVehicle().getType() != ride.getRequest().vehicleType()) {
            return "drives a " + captain.getVehicle().getType();
        }
        double km = captain.getLocation().distanceTo(ride.getPickup());
        if (km > PlatformRules.MATCH_RADIUS_KM) {
            return "too far (" + Location.km(km) + " at " + captain.getLocation() + ")";
        }
        if (ride.getRequest().paymentMethod() == PaymentMethod.CASH && captain.isBlockedForCash()) {
            return "blocked for cash rides (owes " + captain.getDuesOwed() + ")";
        }
        if (ride.isExcluded(captain)) {
            return "already rejected or cancelled this ride";
        }
        return null;
    }

    public List<Captain> eligibleCaptains(Ride ride, LocalDateTime now) {
        return captainService.all().stream()
                .filter(c -> ineligibilityReason(c, ride, now) == null)
                .sorted(CaptainService.nearestFirst(ride.getPickup()))
                .toList();
    }

    /**
     * Offers the ride to eligible captains, nearest first. A captain rejects trips longer than they like.
     * After 3 rejections, or when nobody is left, the ride is cancelled as NO_CAPTAIN_AVAILABLE.
     */
    public Captain dispatch(Ride ride) throws NoCaptainAvailableException, InvalidRideStatusException {
        LocalDateTime now = clock.now();
        for (Captain c : captainService.all()) {
            String reason = ineligibilityReason(c, ride, now);
            if (reason != null && c.getVehicle().getType() == ride.getRequest().vehicleType()) {
                ride.logOffer("skip  " + c + ": " + reason);
            }
        }
        int rejections = 0;
        for (Captain captain : eligibleCaptains(ride, now)) {
            double away = captain.getLocation().distanceTo(ride.getPickup());
            captain.receiveOffer();
            if (captain.declinesTrip(ride.getEstimate().distanceKm())) {
                rejections++;
                ride.excludeCaptain(captain);
                ride.logOffer("offer " + captain + ", " + Location.km(away) + " away -> REJECTED: "
                        + Location.km(ride.getEstimate().distanceKm()) + " trip is over their "
                        + Location.km(captain.getMaxPreferredTripKm()) + " limit");
                if (rejections >= PlatformRules.MAX_REJECTIONS) {
                    break;
                }
                continue;
            }
            try {
                captain.acceptRide(ride.getId(), now);
            } catch (CaptainBusyException e) {
                throw new IllegalStateException("An eligible captain must be available", e);
            }
            long eta = FareService.travelMinutes(captain.getVehicle(), captain.getLocation(), ride.getPickup(), now);
            ride.assignCaptain(captain, now, eta);
            ride.logOffer("offer " + captain + ", " + Location.km(away) + " away -> ACCEPTED, arriving in " + eta + " min");
            return captain;
        }
        String why = rejections >= PlatformRules.MAX_REJECTIONS
                ? PlatformRules.MAX_REJECTIONS + " captains rejected the trip"
                : "no eligible " + ride.getRequest().vehicleType() + " captain within "
                + Location.km(PlatformRules.MATCH_RADIUS_KM) + " of " + ride.getPickup();
        ride.cancel(CancellationReason.NO_CAPTAIN_AVAILABLE, CancellationReason.Party.SYSTEM, Money.ZERO, now);
        throw new NoCaptainAvailableException(ride.getId() + " cancelled: " + why);
    }
}
