package com.ridehailing.model.user;

import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.vehicle.Vehicle;

import java.time.LocalDateTime;
import java.util.Objects;

/** A driver. Has-a Vehicle (composition: set once, never replaced). */
public class Captain extends User {
    public static final double DEFAULT_MAX_TRIP_KM = 60;

    private static int nextNumber = 2001;

    private final Vehicle vehicle;
    private final double maxPreferredTripKm;
    private CaptainStatus status = CaptainStatus.KYC_PENDING;
    private Money duesOwed;
    private int offersReceived;
    private int offersAccepted;
    private String currentRideId;
    private LocalDateTime freeSince;

    public Captain(String name, String phone, Vehicle vehicle, Location location) {
        this(name, phone, vehicle, location, DEFAULT_MAX_TRIP_KM);
    }

    /** A captain who only takes trips up to maxPreferredTripKm. */
    public Captain(String name, String phone, Vehicle vehicle, Location location, double maxPreferredTripKm) {
        this(name, phone, vehicle, location, maxPreferredTripKm, 0, 0, Money.ZERO);
    }

    /** An existing captain who brings past ratings and opening dues. */
    public Captain(String name, String phone, Vehicle vehicle, Location location, double maxPreferredTripKm,
                   int pastRatings, int pastStarsTotal, Money openingDues) {
        super("CAP-" + nextNumber++, name, phone, location, pastRatings, pastStarsTotal);
        if (maxPreferredTripKm <= 0) {
            throw new IllegalArgumentException("Preferred trip length must be positive");
        }
        this.vehicle = Objects.requireNonNull(vehicle, "vehicle");
        this.maxPreferredTripKm = maxPreferredTripKm;
        this.duesOwed = Objects.requireNonNull(openingDues, "openingDues");
    }

    @Override
    public String getRole() {
        return "Captain";
    }

    public void verifyKyc() {
        if (status != CaptainStatus.KYC_PENDING) {
            throw new IllegalStateException(getName() + " has already passed KYC");
        }
        status = CaptainStatus.OFFLINE;
    }

    public void goOnline(Location at, LocalDateTime time) throws CaptainNotEligibleException {
        if (status == CaptainStatus.KYC_PENDING) {
            throw new CaptainNotEligibleException(getName() + " cannot go online: KYC is still pending");
        }
        if (status != CaptainStatus.OFFLINE) {
            throw new CaptainNotEligibleException(getName() + " is already online");
        }
        moveTo(at);
        status = CaptainStatus.AVAILABLE;
        freeSince = time;
    }

    public void goOffline() throws CaptainBusyException {
        if (status == CaptainStatus.ON_RIDE) {
            throw new CaptainBusyException(getName() + " is on " + currentRideId + " and cannot go offline");
        }
        if (status == CaptainStatus.AVAILABLE) {
            status = CaptainStatus.OFFLINE;
        }
    }

    public void receiveOffer() {
        offersReceived++;
    }

    /** A captain turns down trips longer than they like to drive. */
    public boolean declinesTrip(double tripKm) {
        return tripKm > maxPreferredTripKm;
    }

    public void acceptRide(String rideId, LocalDateTime time) throws CaptainBusyException {
        if (status != CaptainStatus.AVAILABLE) {
            throw new CaptainBusyException(getName() + " is " + status.getLabel().toLowerCase() + " and cannot accept " + rideId);
        }
        offersAccepted++;
        status = CaptainStatus.ON_RIDE;
        currentRideId = rideId;
    }

    public void reachPickup(Location pickup) {
        requireOnRide();
        moveTo(pickup);
    }

    public void finishRide(Location drop, LocalDateTime time) {
        requireOnRide();
        moveTo(drop);
        becomeFree(time);
    }

    /** The ride ended without a trip (cancelled, no-show, or the captain pulled out). */
    public void leaveRide(LocalDateTime time) {
        requireOnRide();
        becomeFree(time);
    }

    private void becomeFree(LocalDateTime time) {
        status = CaptainStatus.AVAILABLE;
        currentRideId = null;
        freeSince = time;
    }

    private void requireOnRide() {
        if (status != CaptainStatus.ON_RIDE) {
            throw new IllegalStateException(getName() + " is not on a ride");
        }
    }

    /** A captain is never free before their last drop time. */
    public boolean isFreeBefore(LocalDateTime now) {
        return freeSince != null && !freeSince.isAfter(now);
    }

    public void addDues(Money amount) {
        duesOwed = duesOwed.plus(amount);
    }

    /** The captain pays the platform everything owed; returns the amount paid. */
    public Money settleDues() {
        Money paid = duesOwed;
        duesOwed = Money.ZERO;
        return paid;
    }

    public boolean isBlockedForCash() {
        return duesOwed.isGreaterThan(PlatformRules.CASH_DUES_LIMIT);
    }

    public boolean isFlagged() {
        return getRatingCount() >= 5 && getAverageRating() < 4.0;
    }

    public int getAcceptanceRate() {
        return offersReceived == 0 ? 0 : offersAccepted * 100 / offersReceived;
    }

    public Vehicle getVehicle() {
        return vehicle;
    }

    public double getMaxPreferredTripKm() {
        return maxPreferredTripKm;
    }

    public CaptainStatus getStatus() {
        return status;
    }

    public Money getDuesOwed() {
        return duesOwed;
    }

    public int getOffersReceived() {
        return offersReceived;
    }

    public int getOffersAccepted() {
        return offersAccepted;
    }

    public String getCurrentRideId() {
        return currentRideId;
    }

    public LocalDateTime getFreeSince() {
        return freeSince;
    }
}
