package com.ridehailing.service;

import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.NoCaptainAvailableException;
import com.ridehailing.exception.PaymentPendingException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.common.ServiceArea;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideRequest;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.user.User;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.time.SimulatedClock;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Runs a ride from booking to payment: book -> assign -> arrive -> start -> drop -> pay, plus cancellations. */
public class RideService {
    private final SimulatedClock clock;
    private final CaptainService captainService;
    private final FareService fareService;
    private final MatchingService matchingService;
    private final PaymentService paymentService;
    private final EarningsService earningsService;
    private final List<Notifier> notifiers;
    private final Random otpRandom;
    private final List<Ride> rides = new ArrayList<>();

    public RideService(SimulatedClock clock, CaptainService captainService, FareService fareService,
                       MatchingService matchingService, PaymentService paymentService,
                       EarningsService earningsService, List<Notifier> notifiers, long otpSeed) {
        this.clock = clock;
        this.captainService = captainService;
        this.fareService = fareService;
        this.matchingService = matchingService;
        this.paymentService = paymentService;
        this.earningsService = earningsService;
        this.notifiers = List.copyOf(notifiers);
        this.otpRandom = new Random(otpSeed);
    }

    public List<Ride> rides() {
        return Collections.unmodifiableList(rides);
    }

    // ---------------------------------------------------------------- estimates and booking

    public List<FareEstimate> fareEstimates(Location pickup, Location drop) {
        List<FareEstimate> estimates = new ArrayList<>();
        for (VehicleType type : VehicleType.values()) {
            estimates.add(estimateFor(type, pickup, drop, clock.now()));
        }
        return estimates;
    }

    private FareEstimate estimateFor(VehicleType type, Location pickup, Location drop, LocalDateTime now) {
        List<Captain> free = captainService.freeCaptainsNear(type, pickup, PlatformRules.MATCH_RADIUS_KM, now);
        long openRequests = rides.stream()
                .filter(r -> r.getStatus() == RideStatus.REQUESTED)
                .filter(r -> r.getPickup().isWithinKm(pickup, PlatformRules.MATCH_RADIUS_KM))
                .count();
        var surge = fareService.surge(ServiceArea.isPeakHour(now), ServiceArea.isHotspot(pickup),
                (int) openRequests, free.size());
        long eta = free.isEmpty() ? FareEstimate.NO_CAPTAIN
                : FareService.travelMinutes(free.get(0).getVehicle(), free.get(0).getLocation(), pickup, now);
        return fareService.estimate(type, pickup, drop, now, surge, eta);
    }

    /** Cash by default. */
    public Ride bookRide(Customer customer, Location pickup, Location drop, VehicleType type, int passengers)
            throws RideHailingException {
        return bookRide(customer, pickup, drop, type, passengers, PaymentMethod.CASH);
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop, VehicleType type, int passengers,
                         PaymentMethod method) throws RideHailingException {
        return bookRide(customer, pickup, drop, type, passengers, method, null);
    }

    public Ride bookRide(Customer customer, Location pickup, Location drop, VehicleType type, int passengers,
                         PaymentMethod method, String couponCode) throws RideHailingException {
        LocalDateTime now = clock.now();
        RideRequest request = new RideRequest(customer, pickup, drop, type, passengers, method, couponCode, now);
        validate(request);
        FareEstimate estimate = estimateFor(type, pickup, drop, now);
        Ride ride = new Ride(request, String.format("%04d", otpRandom.nextInt(10_000)), estimate.surge(), estimate);
        rides.add(ride);
        customer.recordRide(ride);
        notify(customer, RideEvent.RIDE_REQUESTED, "Looking for a " + type + " for " + ride.getId());
        try {
            matchingService.dispatch(ride);
        } catch (NoCaptainAvailableException e) {
            notify(customer, RideEvent.RIDE_CANCELLED, e.getMessage());
            throw e;
        }
        announceCaptain(ride);
        return ride;
    }

    private void validate(RideRequest r) throws RideHailingException {
        Customer customer = r.customer();
        ServiceArea.requireInside(r.pickup(), "Pickup");
        ServiceArea.requireInside(r.drop(), "Drop");
        double km = r.tripKm();
        if (km < PlatformRules.MIN_TRIP_KM || km > PlatformRules.MAX_TRIP_KM) {
            throw new InvalidBookingException("A " + Location.km(km) + " trip is outside the allowed "
                    + PlatformRules.MIN_TRIP_KM + " to " + PlatformRules.MAX_TRIP_KM + " km");
        }
        var active = customer.findActiveRide();
        if (active.isPresent()) {
            throw new ActiveRideExistsException(customer.getName() + " already has an active ride " + active.get().getId());
        }
        var unpaid = customer.findUnpaidRide();
        if (unpaid.isPresent()) {
            throw new PaymentPendingException(customer.getName() + " must first pay for " + unpaid.get().getId()
                    + " (" + unpaid.get().getReceipt().total() + ")");
        }
        if (!r.vehicleType().canCarry(r.passengers())) {
            throw new InvalidBookingException(r.vehicleType() + " rides carry at most "
                    + r.vehicleType().getSeats() + " passenger(s), not " + r.passengers());
        }
        double fromCustomer = customer.getLocation().distanceTo(r.pickup());
        if (fromCustomer > PlatformRules.PICKUP_RADIUS_KM) {
            throw new InvalidBookingException("Pickup " + r.pickup() + " is " + Location.km(fromCustomer) + " from "
                    + customer.getName() + " at " + customer.getLocation() + " (max " + Location.km(PlatformRules.PICKUP_RADIUS_KM) + ")");
        }
        if (r.couponCode() != null) {
            if (!fareService.isKnownCoupon(r.couponCode())) {
                throw new InvalidBookingException("Unknown coupon " + r.couponCode());
            }
            if (customer.hasUsedCoupon(r.couponCode())) {
                throw new InvalidBookingException(customer.getName() + " has already used coupon " + r.couponCode());
            }
        }
    }

    private void announceCaptain(Ride ride) {
        Captain captain = ride.getCaptain();
        notify(ride.getCustomer(), RideEvent.CAPTAIN_ASSIGNED, captain.getName() + " ("
                + captain.getVehicle().getRegistrationNumber() + ") arrives by " + SimulatedClock.format(ride.getEtaAt())
                + ". OTP " + ride.revealOtpTo(ride.getCustomer()));
        notify(captain, RideEvent.CAPTAIN_ASSIGNED, "New ride " + ride.getId() + ": pick up "
                + ride.getCustomer().getName() + " at " + ride.getPickup());
    }

    // ---------------------------------------------------------------- the trip

    public void captainArrived(Ride ride) throws InvalidRideStatusException {
        LocalDateTime now = clock.now();
        if (ride.getStatus() == RideStatus.CAPTAIN_ASSIGNED && !now.isBefore(ride.getEtaAt())) {
            ride.getCaptain().reachPickup(ride.getPickup());
        }
        ride.markArrived(now);
        notify(ride.getCustomer(), RideEvent.CAPTAIN_ARRIVED, ride.getCaptain().getName() + " is waiting at " + ride.getPickup());
    }

    /** Only the ride's own customer gets the OTP; anyone else gets IllegalArgumentException. */
    public String otpFor(Ride ride, Customer requester) {
        return ride.revealOtpTo(requester);
    }

    public void startTrip(Ride ride, String otp) throws InvalidRideStatusException, InvalidOtpException {
        ride.checkStatus("start", RideStatus.CAPTAIN_ARRIVED);
        LocalDateTime now = clock.now();
        long minutes = FareService.travelMinutes(ride.getCaptain().getVehicle(), ride.getPickup(), ride.getDrop(), now);
        try {
            ride.start(otp, now, minutes);
        } catch (InvalidOtpException e) {
            if (ride.getStatus() == RideStatus.CANCELLED) {
                ride.getCaptain().leaveRide(now);
                notifyBoth(ride, RideEvent.RIDE_CANCELLED, ride.getId() + " cancelled after three wrong OTPs, no fee");
            }
            throw e;
        }
        notify(ride.getCustomer(), RideEvent.RIDE_STARTED, "On the way to " + ride.getDrop()
                + ", arriving by " + SimulatedClock.format(ride.getExpectedDropAt()));
    }

    public void changeDestination(Ride ride, Location newDrop) throws RideHailingException {
        ServiceArea.requireInside(newDrop, "New drop");
        LocalDateTime now = clock.now();
        Location here = ride.positionAt(now);
        long minutes = FareService.travelMinutes(ride.getCaptain().getVehicle(), here, newDrop, now);
        ride.changeDestination(newDrop, now, minutes);
        notifyBoth(ride, RideEvent.DESTINATION_CHANGED, ride.getId() + " now goes to " + newDrop
                + ", arriving by " + SimulatedClock.format(ride.getExpectedDropAt()));
    }

    public FareReceipt endEarly(Ride ride) throws InvalidRideStatusException {
        ride.endEarly(clock.now());
        notifyBoth(ride, RideEvent.RIDE_ENDED_EARLY, ride.getId() + " ended early at " + ride.getDrop());
        return closeTrip(ride);
    }

    public FareReceipt reachDestination(Ride ride) throws InvalidRideStatusException {
        ride.reachDestination(clock.now());
        return closeTrip(ride);
    }

    private FareReceipt closeTrip(Ride ride) throws InvalidRideStatusException {
        LocalDateTime now = clock.now();
        ride.getCaptain().finishRide(ride.getDrop(), now);
        ride.getCustomer().updateLocation(ride.getDrop());
        FareReceipt receipt = fareService.receiptFor(ride);
        ride.attachReceipt(receipt);
        return receipt;
    }

    // ---------------------------------------------------------------- payment

    public Payable pay(Ride ride) throws InvalidRideStatusException {
        return pay(ride, ride.getRequest().paymentMethod());
    }

    /** Also used to retry a PAYMENT_PENDING ride with any method. A COMPLETED ride can never be paid again. */
    public Payable pay(Ride ride, PaymentMethod method) throws InvalidRideStatusException {
        ride.ensurePayable();
        LocalDateTime now = clock.now();
        FareReceipt receipt = ride.getReceipt();
        Customer customer = ride.getCustomer();
        Payable payment = paymentService.paymentFor(method, customer, ride.getCaptain(), now);
        if (paymentService.collect(payment, receipt.total()) == PaymentStatus.SUCCESS) {
            ride.complete(method, now);
            customer.clearOutstandingFees(receipt.previousFees());
            if (!receipt.couponDiscount().isZero()) {
                customer.markCouponUsed(receipt.couponCode());
            }
            earningsService.record(ride);
            notify(customer, RideEvent.PAYMENT_SUCCESS, payment.resultMessage());
            notifyBoth(ride, RideEvent.RIDE_COMPLETED, ride.getId() + " completed, " + receipt.total() + " by " + method);
        } else {
            ride.markPaymentPending(method, payment.resultMessage(), now);
            notify(customer, RideEvent.PAYMENT_FAILED, payment.resultMessage() + ". Please retry with another method");
        }
        return payment;
    }

    // ---------------------------------------------------------------- cancellations

    /** Free while searching or within 2 minutes of assignment; otherwise the late-cancel fee goes on the next ride. */
    public Money cancelByCustomer(Ride ride) throws InvalidRideStatusException {
        ride.checkStatus("cancel", RideStatus.REQUESTED, RideStatus.CAPTAIN_ASSIGNED, RideStatus.CAPTAIN_ARRIVED);
        LocalDateTime now = clock.now();
        Money lateFee = ride.getRequest().vehicleType().getLateCancelFee();
        Money fee = switch (ride.getStatus()) {
            case REQUESTED -> Money.ZERO;
            case CAPTAIN_ASSIGNED -> Duration.between(ride.getAssignedAt(), now).toSeconds()
                    <= PlatformRules.FREE_CANCEL_MINUTES * 60L ? Money.ZERO : lateFee;
            default -> lateFee;
        };
        endWithoutTrip(ride, CancellationReason.CUSTOMER_CHANGED_PLANS, CancellationReason.Party.CUSTOMER, fee, now);
        return fee;
    }

    /** The captain waited 5+ minutes at the pickup and the customer did not come. */
    public Money reportNoShow(Ride ride) throws InvalidRideStatusException {
        ride.checkStatus("report a no-show for", RideStatus.CAPTAIN_ARRIVED);
        LocalDateTime now = clock.now();
        long waited = Duration.between(ride.getArrivedAt(), now).toMinutes();
        if (waited < PlatformRules.NO_SHOW_WAIT_MINUTES) {
            throw new InvalidRideStatusException(ride.getCaptain().getName() + " has waited " + waited
                    + " min; a no-show needs " + PlatformRules.NO_SHOW_WAIT_MINUTES + " min");
        }
        Money fee = ride.getRequest().vehicleType().getNoShowFee();
        endWithoutTrip(ride, CancellationReason.CUSTOMER_NO_SHOW, CancellationReason.Party.CAPTAIN, fee, now);
        return fee;
    }

    private void endWithoutTrip(Ride ride, CancellationReason reason, CancellationReason.Party party, Money fee,
                                LocalDateTime now) throws InvalidRideStatusException {
        Captain captain = ride.getCaptain();
        ride.cancel(reason, party, fee, now);
        if (captain != null) {
            captain.leaveRide(now);
        }
        if (!fee.isZero()) {
            ride.getCustomer().addOutstandingFee(new OutstandingFee(ride.getId(), captain, fee, reason));
        }
        notifyBoth(ride, RideEvent.RIDE_CANCELLED, ride.getId() + " cancelled (" + reason.getLabel() + ")"
                + (fee.isZero() ? ", no fee" : ", fee " + fee + " will be added to the next ride"));
    }

    /** Free for the customer: the ride goes back to matching and this captain is excluded. Returns the new captain. */
    public Captain cancelByCaptain(Ride ride) throws RideHailingException {
        LocalDateTime now = clock.now();
        Captain leaving = ride.getCaptain();
        ride.releaseCaptain(now);
        leaving.leaveRide(now);
        notify(ride.getCustomer(), RideEvent.RIDE_REQUESTED, leaving.getName() + " cancelled, finding another captain");
        try {
            matchingService.dispatch(ride);
        } catch (NoCaptainAvailableException e) {
            notify(ride.getCustomer(), RideEvent.RIDE_CANCELLED, e.getMessage());
            throw e;
        }
        announceCaptain(ride);
        return ride.getCaptain();
    }

    // ---------------------------------------------------------------- notifications

    private void notify(User recipient, RideEvent event, String message) {
        for (Notifier notifier : notifiers) {
            if (notifier.handles(event)) {
                notifier.notify(recipient, event, message);
            }
        }
    }

    private void notifyBoth(Ride ride, RideEvent event, String message) {
        notify(ride.getCustomer(), event, message);
        if (ride.getCaptain() != null) {
            notify(ride.getCaptain(), event, message);
        }
    }
}
