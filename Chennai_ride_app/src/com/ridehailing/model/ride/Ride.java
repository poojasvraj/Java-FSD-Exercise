package com.ridehailing.model.ride;

import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.time.SimulatedClock;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * One trip. There is no setStatus(): every change goes through a method that first checks the current
 * status and throws InvalidRideStatusException for an illegal move. The ride refers to (aggregation)
 * a Customer and a Captain that live on after it.
 */
public class Ride {
    private static final Pattern FOUR_DIGITS = Pattern.compile("\\d{4}");
    private static int nextNumber = 5001;

    private final String id;
    private final RideRequest request;
    private final String otp;
    private final BigDecimal surge;
    private final FareEstimate estimate;
    private final List<TimelineEntry> timeline = new ArrayList<>();
    private final List<String> offerLog = new ArrayList<>();
    private final Set<Captain> excludedCaptains = new HashSet<>();
    /** pickup, [point where the destination changed], drop. */
    private final List<Location> route = new ArrayList<>();

    private RideStatus status = RideStatus.REQUESTED;
    private Captain captain;
    private LocalDateTime assignedAt;
    private LocalDateTime etaAt;
    private LocalDateTime arrivedAt;
    private LocalDateTime startedAt;
    private LocalDateTime legStartedAt;
    private LocalDateTime expectedDropAt;
    private LocalDateTime droppedAt;
    private LocalDateTime completedAt;
    private int wrongOtpAttempts;
    private boolean destinationChanged;
    private boolean reachedDestination;
    private CancellationReason cancellationReason;
    private CancellationReason.Party cancelledBy;
    private Money cancellationFee = Money.ZERO;
    private FareReceipt receipt;
    private PaymentMethod paidWith;
    private boolean captainRated;
    private boolean customerRated;

    /** The surge is locked here, at booking, and never recalculated. */
    public Ride(RideRequest request, String otp, BigDecimal surge, FareEstimate estimate) {
        if (otp == null || !FOUR_DIGITS.matcher(otp).matches()) {
            throw new IllegalArgumentException("The OTP must be 4 digits");
        }
        this.id = "RIDE-" + nextNumber++;
        this.request = Objects.requireNonNull(request, "request");
        this.otp = otp;
        this.surge = Objects.requireNonNull(surge, "surge");
        this.estimate = Objects.requireNonNull(estimate, "estimate");
        route.add(request.pickup());
        route.add(request.drop());
        note(request.requestedAt(), request.vehicleType() + " from " + request.pickup() + " to " + request.drop()
                + ", " + request.passengers() + " passenger(s), surge " + surge.toPlainString() + "x locked");
    }

    // ---------------------------------------------------------------- status guard

    public void checkStatus(String action, RideStatus... allowed) throws InvalidRideStatusException {
        for (RideStatus s : allowed) {
            if (status == s) {
                return;
            }
        }
        throw new InvalidRideStatusException("Cannot " + action + " " + id + " while it is " + status);
    }

    private void moveTo(RideStatus next, LocalDateTime at, String text) {
        status = next;
        note(at, text);
    }

    private void note(LocalDateTime at, String text) {
        timeline.add(new TimelineEntry(at, status, text));
    }

    // ---------------------------------------------------------------- life cycle

    public void assignCaptain(Captain newCaptain, LocalDateTime at, long etaMinutes) throws InvalidRideStatusException {
        checkStatus("assign a captain to", RideStatus.REQUESTED);
        if (newCaptain.getVehicle().getType() != request.vehicleType()) {
            throw new IllegalArgumentException(newCaptain.getName() + " drives a " + newCaptain.getVehicle().getType()
                    + ", not a " + request.vehicleType());
        }
        captain = newCaptain;
        assignedAt = at;
        etaAt = at.plusMinutes(etaMinutes);
        moveTo(RideStatus.CAPTAIN_ASSIGNED, at, newCaptain + " accepted, " + newCaptain.getVehicle()
                + ", arriving by " + SimulatedClock.format(etaAt));
    }

    public void markArrived(LocalDateTime at) throws InvalidRideStatusException {
        checkStatus("mark the captain arrived for", RideStatus.CAPTAIN_ASSIGNED);
        if (at.isBefore(etaAt)) {
            throw new InvalidRideStatusException("No teleporting: " + captain.getName() + " can reach "
                    + getPickup() + " only at " + SimulatedClock.format(etaAt));
        }
        if (!captain.getLocation().isWithinMeters(getPickup(), PlatformRules.ARRIVAL_RADIUS_METERS)) {
            throw new InvalidRideStatusException(captain.getName() + " is not within "
                    + PlatformRules.ARRIVAL_RADIUS_METERS + " m of " + getPickup());
        }
        arrivedAt = at;
        moveTo(RideStatus.CAPTAIN_ARRIVED, at, captain.getName() + " is waiting at " + getPickup());
    }

    /** Only the ride's own customer may see the OTP. */
    public String revealOtpTo(Customer who) {
        if (!request.customer().equals(who)) {
            throw new IllegalArgumentException("Only " + request.customer().getName() + " may see the OTP of " + id);
        }
        return otp;
    }

    /** Three wrong OTPs cancel the ride (OTP_FAILED, no fee). */
    public void start(String enteredOtp, LocalDateTime at, long expectedMinutes)
            throws InvalidRideStatusException, InvalidOtpException {
        checkStatus("start", RideStatus.CAPTAIN_ARRIVED);
        if (!otp.equals(enteredOtp)) {
            wrongOtpAttempts++;
            int left = PlatformRules.MAX_OTP_ATTEMPTS - wrongOtpAttempts;
            if (left == 0) {
                cancel(CancellationReason.OTP_FAILED, CancellationReason.Party.SYSTEM, Money.ZERO, at);
            } else {
                note(at, "Wrong OTP " + enteredOtp + " (" + left + " attempt(s) left)");
            }
            throw new InvalidOtpException(id, left);
        }
        startedAt = at;
        legStartedAt = at;
        expectedDropAt = at.plusMinutes(expectedMinutes);
        moveTo(RideStatus.IN_PROGRESS, at, "OTP verified, trip started, drop expected at " + SimulatedClock.format(expectedDropAt));
    }

    /** Where the vehicle is now, assuming steady progress along the current leg. */
    public Location positionAt(LocalDateTime at) throws InvalidRideStatusException {
        checkStatus("track", RideStatus.IN_PROGRESS);
        Location from = route.get(route.size() - 2);
        Location to = getDrop();
        if (reachedDestination) {
            return to;
        }
        long legMinutes = Duration.between(legStartedAt, expectedDropAt).toMinutes();
        long elapsed = Duration.between(legStartedAt, at).toMinutes();
        double fraction = legMinutes <= 0 ? 1.0 : Math.min(1.0, Math.max(0.0, (double) elapsed / legMinutes));
        return from.pointTowards(to, fraction,
                String.format(Locale.ROOT, "%.0f%% of the way from %s to %s", fraction * 100, from.getName(), to.getName()));
    }

    /** Allowed once per ride, from the vehicle's current position. */
    public void changeDestination(Location newDrop, LocalDateTime at, long minutesFromHere) throws InvalidRideStatusException {
        checkStatus("change the destination of", RideStatus.IN_PROGRESS);
        if (reachedDestination) {
            throw new InvalidRideStatusException(id + " has already reached its drop");
        }
        if (destinationChanged) {
            throw new InvalidRideStatusException("The destination of " + id + " can be changed only once");
        }
        Location here = positionAt(at);
        Location oldDrop = getDrop();
        route.set(route.size() - 1, here);
        route.add(newDrop);
        legStartedAt = at;
        expectedDropAt = at.plusMinutes(minutesFromHere);
        destinationChanged = true;
        note(at, "Destination changed from " + oldDrop + " to " + newDrop + " at " + here
                + ", drop now expected at " + SimulatedClock.format(expectedDropAt));
    }

    /** The current position becomes the drop; the customer pays only for what was travelled. */
    public void endEarly(LocalDateTime at) throws InvalidRideStatusException {
        checkStatus("end", RideStatus.IN_PROGRESS);
        if (reachedDestination) {
            throw new InvalidRideStatusException(id + " has already reached its drop");
        }
        Location here = positionAt(at);
        route.set(route.size() - 1, here);
        reach(at, "Customer ended the trip early at " + here);
    }

    public void reachDestination(LocalDateTime at) throws InvalidRideStatusException {
        checkStatus("finish", RideStatus.IN_PROGRESS);
        if (reachedDestination) {
            throw new InvalidRideStatusException(id + " has already reached its drop");
        }
        if (at.isBefore(expectedDropAt)) {
            throw new InvalidRideStatusException("No teleporting: " + id + " can reach " + getDrop()
                    + " only at " + SimulatedClock.format(expectedDropAt));
        }
        reach(at, "Reached " + getDrop());
    }

    private void reach(LocalDateTime at, String text) {
        reachedDestination = true;
        droppedAt = at;
        note(at, text);
    }

    public void attachReceipt(FareReceipt newReceipt) throws InvalidRideStatusException {
        checkStatus("bill", RideStatus.IN_PROGRESS);
        if (!reachedDestination) {
            throw new InvalidRideStatusException(id + " has not reached its drop yet");
        }
        if (receipt != null) {
            throw new InvalidRideStatusException(id + " already has a receipt");
        }
        receipt = Objects.requireNonNull(newReceipt, "receipt");
        note(droppedAt, "Fare " + receipt.total() + " (incl. GST)");
    }

    /** Throws unless the trip has ended, has a receipt and is not paid yet. */
    public void ensurePayable() throws InvalidRideStatusException {
        checkStatus("pay for", RideStatus.IN_PROGRESS, RideStatus.PAYMENT_PENDING);
        if (receipt == null) {
            throw new InvalidRideStatusException(id + " has no receipt yet: the trip has not ended");
        }
    }

    /** Can never succeed twice: a COMPLETED ride fails ensurePayable(). */
    public void complete(PaymentMethod method, LocalDateTime at) throws InvalidRideStatusException {
        ensurePayable();
        paidWith = Objects.requireNonNull(method, "method");
        completedAt = at;
        moveTo(RideStatus.COMPLETED, at, "Paid " + receipt.total() + " by " + method);
    }

    public void markPaymentPending(PaymentMethod attempted, String reason, LocalDateTime at) throws InvalidRideStatusException {
        ensurePayable();
        moveTo(RideStatus.PAYMENT_PENDING, at, attempted + " payment failed: " + reason);
    }

    /** IN_PROGRESS rides cannot be cancelled. */
    public void cancel(CancellationReason reason, CancellationReason.Party party, Money fee, LocalDateTime at)
            throws InvalidRideStatusException {
        if (!status.canBeCancelled()) {
            throw new InvalidRideStatusException("Cannot cancel " + id + " while it is " + status);
        }
        if (!reason.canBeUsedBy(party)) {
            throw new IllegalArgumentException(party + " cannot cancel with reason " + reason);
        }
        cancellationReason = reason;
        cancelledBy = party;
        cancellationFee = Objects.requireNonNull(fee, "fee");
        moveTo(RideStatus.CANCELLED, at, "Cancelled: " + reason.getLabel()
                + (fee.isZero() ? ", no fee" : ", fee " + fee + " added to the customer's next ride"));
    }

    /** The captain pulled out after accepting: back to REQUESTED, and that captain is never offered this ride again. */
    public void releaseCaptain(LocalDateTime at) throws InvalidRideStatusException {
        checkStatus("release the captain of", RideStatus.CAPTAIN_ASSIGNED, RideStatus.CAPTAIN_ARRIVED);
        Captain leaving = captain;
        excludedCaptains.add(leaving);
        captain = null;
        assignedAt = null;
        etaAt = null;
        arrivedAt = null;
        moveTo(RideStatus.REQUESTED, at, leaving.getName() + " cancelled after accepting, searching again");
    }

    public void excludeCaptain(Captain rejected) {
        excludedCaptains.add(rejected);
    }

    public boolean isExcluded(Captain candidate) {
        return excludedCaptains.contains(candidate);
    }

    public void logOffer(String line) {
        offerLog.add(line);
    }

    public void markCaptainRated() throws InvalidRideStatusException {
        checkStatus("rate the captain of", RideStatus.COMPLETED);
        if (captainRated) {
            throw new InvalidRideStatusException("The captain of " + id + " has already been rated");
        }
        captainRated = true;
    }

    public void markCustomerRated() throws InvalidRideStatusException {
        checkStatus("rate the customer of", RideStatus.COMPLETED);
        if (customerRated) {
            throw new InvalidRideStatusException("The customer of " + id + " has already been rated");
        }
        customerRated = true;
    }

    // ---------------------------------------------------------------- measurements

    /** Sum of the legs actually travelled. The captain's drive to the pickup is never billed. */
    public double actualDistanceKm() {
        double km = 0;
        for (int i = 1; i < route.size(); i++) {
            km += route.get(i - 1).distanceTo(route.get(i));
        }
        return km;
    }

    public long tripMinutes() {
        return startedAt == null || droppedAt == null ? 0 : Duration.between(startedAt, droppedAt).toMinutes();
    }

    public long waitingMinutes() {
        return arrivedAt == null || startedAt == null ? 0 : Duration.between(arrivedAt, startedAt).toMinutes();
    }

    public String timelineAsText() {
        return timeline.stream().map(e -> "    " + e).collect(Collectors.joining(System.lineSeparator()));
    }

    // ---------------------------------------------------------------- getters

    public String getId() { return id; }
    public RideRequest getRequest() { return request; }
    public Customer getCustomer() { return request.customer(); }
    public Location getPickup() { return route.get(0); }
    public Location getDrop() { return route.get(route.size() - 1); }
    public List<Location> getRoute() { return Collections.unmodifiableList(route); }
    public RideStatus getStatus() { return status; }
    public Captain getCaptain() { return captain; }
    public BigDecimal getSurge() { return surge; }
    public FareEstimate getEstimate() { return estimate; }
    public LocalDateTime getAssignedAt() { return assignedAt; }
    public LocalDateTime getEtaAt() { return etaAt; }
    public LocalDateTime getArrivedAt() { return arrivedAt; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getExpectedDropAt() { return expectedDropAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public CancellationReason getCancellationReason() { return cancellationReason; }
    public CancellationReason.Party getCancelledBy() { return cancelledBy; }
    public Money getCancellationFee() { return cancellationFee; }
    public FareReceipt getReceipt() { return receipt; }
    public PaymentMethod getPaidWith() { return paidWith; }
    public List<TimelineEntry> getTimeline() { return Collections.unmodifiableList(timeline); }
    public List<String> getOfferLog() { return Collections.unmodifiableList(offerLog); }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Ride other && id.equals(other.id));
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return id + " " + request.vehicleType() + " " + getPickup() + " -> " + getDrop() + " [" + status + "]";
    }
}
