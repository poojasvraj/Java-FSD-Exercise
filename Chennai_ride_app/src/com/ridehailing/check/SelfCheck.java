package com.ridehailing.check;

import com.ridehailing.app.ChennaiWorld;
import com.ridehailing.exception.ActiveRideExistsException;
import com.ridehailing.exception.CaptainBusyException;
import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.exception.InvalidBookingException;
import com.ridehailing.exception.InvalidOtpException;
import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.exception.OutOfServiceAreaException;
import com.ridehailing.exception.PaymentPendingException;
import com.ridehailing.model.common.ChennaiPlaces;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.payment.PaymentStatus;
import com.ridehailing.model.payment.WalletPayment;
import com.ridehailing.model.ride.CancellationReason;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.CaptainStatus;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.model.vehicle.Vehicle;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.PushNotifier;
import com.ridehailing.notification.RideEvent;
import com.ridehailing.notification.SmsNotifier;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.FareService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static com.ridehailing.model.common.ChennaiPlaces.CHENNAI_CENTRAL;
import static com.ridehailing.model.common.ChennaiPlaces.EGMORE;
import static com.ridehailing.model.common.ChennaiPlaces.GUINDY;
import static com.ridehailing.model.common.ChennaiPlaces.MYLAPORE;
import static com.ridehailing.model.common.ChennaiPlaces.TAMBARAM;
import static com.ridehailing.model.common.ChennaiPlaces.T_NAGAR;

/** A tiny test runner: each check prints PASS or FAIL, and the exit code is 1 if anything failed. */
public final class SelfCheck {

    @FunctionalInterface
    private interface Step {
        void run() throws Exception;
    }

    private static int passed;
    private static int failed;
    private static int plateNumber;

    private SelfCheck() {
    }

    public static void main(String[] args) throws Exception {
        System.out.println("=".repeat(96));
        System.out.println("  SELF-CHECK");
        System.out.println("=".repeat(96));
        valueObjects();
        vehicles();
        fares();
        rideLifeCycle();
        cancellations();
        paymentsAndMatching();
        ratingsAndNotifications();
        System.out.println();
        System.out.println(passed + " passed, " + failed + " failed, " + (passed + failed) + " checks");
        System.exit(failed == 0 ? 0 : 1);
    }

    // ---------------------------------------------------------------- M1, M2

    private static void valueObjects() {
        check("Money.of(\"10.005\") rounds HALF_UP to ₹10.01", Money.of("10.005").toString().equals("₹10.01"));
        checkThrows("Money.of(10).minus(Money.of(20)) is refused", IllegalArgumentException.class,
                () -> Money.of(10).minus(Money.of(20)));
        check("Two Money.of(20) objects are equal", Money.of(20).equals(Money.of("20.00"))
                && Money.of(20).hashCode() == Money.of("20.00").hashCode());
        check("Money prints as ₹1,234.50", Money.of("1234.5").toString().equals("₹1,234.50"));
        check("Locations are equal by coordinates, not name",
                new Location("A", 13.0, 80.2).equals(new Location("B", 13.0, 80.2)));
        double km = EGMORE.distanceTo(TAMBARAM);
        check("Egmore -> Tambaram is about 24 km by haversine", km > 23.5 && km < 24.5);
    }

    private static void vehicles() {
        checkThrows("new Bike(\"KA-01-AB-1234\", ...) is refused (not a TN plate)", IllegalArgumentException.class,
                () -> new Bike("KA-01-AB-1234", "Splendor"));
        check("Bike, 1 km, 3 min costs the minimum fare ₹25.00",
                new Bike(plate(), "Splendor").calculateBaseFare(1, 3).equals(Money.of(25)));
        Vehicle cab = new CabEconomy(plate(), "Dzire");
        check("A cab in a congested zone at peak drives at 60% of 32 km/h (9.6 km = 30 min)",
                cab.travelMinutes(9.6, true, true) == 30 && cab.travelMinutes(9.6, false, true) == 15);
        check("CabPremium overrides the cab average speed (42 vs 40 km/h)",
                new CabPremium(plate(), "Innova").averageSpeedKmph() == 42 && cab.averageSpeedKmph() == 40);
    }

    // ---------------------------------------------------------------- M5, M9 worked examples

    private static void fares() {
        FareService fares = new FareService();
        FareReceipt example1 = fares.receipt("WE-1", new CabEconomy(plate(), "Dzire"), 10, 25, 0,
                BigDecimal.ONE, false, null, List.of());
        check("Worked Example 1: subtotal ₹227.50, GST ₹11.38, total ₹238.88",
                example1.subtotal().equals(Money.of("227.50")) && example1.gst().equals(Money.of("11.38"))
                        && example1.total().equals(Money.of("238.88")));

        Captain noShowCaptain = new Captain("Ravi", "+91 90000 00001", new Bike(plate(), "Splendor"), EGMORE);
        Captain rideCaptain = new Captain("Murugan", "+91 90000 00002", new Auto(plate(), "Bajaj RE"), EGMORE);
        FareReceipt example2 = fares.receipt("WE-2", rideCaptain.getVehicle(), 8, 20, 6, new BigDecimal("1.2"), true,
                "FIRSTRIDE", List.of(new OutstandingFee("RIDE-0", noShowCaptain, Money.of(25), CancellationReason.CUSTOMER_NO_SHOW)));
        check("Worked Example 2: waiting ₹3, surge ₹26.60, night ₹31.92, trip fare ₹194.52",
                example2.waitingCharge().equals(Money.of(3)) && example2.surgeCharge().equals(Money.of("26.60"))
                        && example2.nightCharge().equals(Money.of("31.92")) && example2.tripFare().equals(Money.of("194.52")));
        check("Worked Example 2: subtotal ₹169.52, GST ₹8.48, total ₹178.00",
                example2.subtotal().equals(Money.of("169.52")) && example2.gst().equals(Money.of("8.48"))
                        && example2.total().equals(Money.of("178.00")));

        EarningsService.Split split = new EarningsService().split(example2, rideCaptain, true);
        check("Worked Example 3: captain ₹115.62, commission ₹28.90, fee ₹20.00 + ₹5.00, GST ₹8.48",
                split.rideCaptainShare().equals(Money.of("115.62")) && split.rideCommission().equals(Money.of("28.90"))
                        && split.feeCaptainShares().equals(Money.of(20)) && split.feeCommission().equals(Money.of(5))
                        && split.gst().equals(Money.of("8.48")) && split.total().equals(Money.of("178.00")));
        check("Worked Example 3: the cash captain's dues grow by ₹62.38", split.addedDues().equals(Money.of("62.38")));

        check("Surge: peak, hotspot, 4 open requests, 2 free captains = 1.8",
                fares.surge(true, true, 4, 2).compareTo(new BigDecimal("1.8")) == 0);
        check("Surge at 3 PM with 0 free captains = 1.5",
                fares.surge(false, false, 0, 0).compareTo(new BigDecimal("1.5")) == 0);
        check("Surge is capped at 2.0", fares.surge(true, true, 20, 1).compareTo(new BigDecimal("2.0")) == 0);
        FareReceipt cheap = fares.receipt("C-1", new Auto(plate(), "Ape"), 2, 5, 0, BigDecimal.ONE, false, "FIRSTRIDE", List.of());
        check("FIRSTRIDE gives nothing on a trip fare under ₹100", cheap.couponDiscount().isZero());
    }

    // ---------------------------------------------------------------- M4, M8

    private static void rideLifeCycle() throws Exception {
        ChennaiWorld w = new ChennaiWorld(LocalDateTime.of(2026, 12, 15, 15, 0));
        RideService rides = w.rideService();
        SimulatedClock clock = w.clock();
        Captain cab = onlineCaptain(w, new CabEconomy(plate(), "Aura"), EGMORE);
        onlineCaptain(w, new Auto(plate(), "Bajaj RE"), EGMORE);
        Customer asha = customer(w, "Asha", EGMORE);
        Customer bala = customer(w, "Bala", EGMORE);

        checkThrows("Pickup in Mamallapuram", OutOfServiceAreaException.class,
                () -> rides.bookRide(asha, ChennaiPlaces.MAMALLAPURAM, EGMORE, VehicleType.AUTO, 1));
        checkThrows("4 passengers on an Auto", InvalidBookingException.class,
                () -> rides.bookRide(bala, EGMORE, T_NAGAR, VehicleType.AUTO, 4));
        checkThrows("Unknown coupon", InvalidBookingException.class,
                () -> rides.bookRide(bala, EGMORE, T_NAGAR, VehicleType.AUTO, 1, PaymentMethod.CASH, "FREERIDE"));

        Ride ride = rides.bookRide(asha, EGMORE, T_NAGAR, VehicleType.CAB_ECONOMY, 1);
        check("Booking assigns the nearest captain of the right type", ride.getCaptain() == cab
                && ride.getStatus() == RideStatus.CAPTAIN_ASSIGNED && cab.getStatus() == CaptainStatus.ON_RIDE);
        checkThrows("Booking while a ride is active", ActiveRideExistsException.class,
                () -> rides.bookRide(asha, EGMORE, CHENNAI_CENTRAL, VehicleType.AUTO, 1));
        checkThrows("start() while CAPTAIN_ASSIGNED", InvalidRideStatusException.class,
                () -> ride.start("0000", clock.now(), 10));
        checkThrows("Another customer asks for the OTP", IllegalArgumentException.class, () -> rides.otpFor(ride, bala));
        checkThrows("A captain on a ride calls goOffline()", CaptainBusyException.class, cab::goOffline);
        checkThrows("Arriving before the ETA (no teleporting)", InvalidRideStatusException.class,
                () -> rides.captainArrived(ride));

        clock.advanceTo(ride.getEtaAt());
        rides.captainArrived(ride);
        clock.advanceMinutes(3);
        checkThrows("A no-show after 3 minutes is refused", InvalidRideStatusException.class, () -> rides.reportNoShow(ride));
        rides.startTrip(ride, rides.otpFor(ride, asha));
        checkThrows("Cancelling an IN_PROGRESS ride", InvalidRideStatusException.class, () -> rides.cancelByCustomer(ride));
        checkThrows("Reaching the drop before the expected time", InvalidRideStatusException.class,
                () -> rides.reachDestination(ride));
        clock.advanceMinutes(3);
        rides.changeDestination(ride, MYLAPORE);
        checkThrows("Changing the destination twice", InvalidRideStatusException.class,
                () -> rides.changeDestination(ride, GUINDY));
        clock.advanceTo(ride.getExpectedDropAt());
        FareReceipt receipt = rides.reachDestination(ride);
        check("The bill follows the real route: pickup -> change point -> new drop",
                ride.getRoute().size() == 3 && ride.getDrop().equals(MYLAPORE)
                        && receipt.distanceKm().doubleValue() > EGMORE.distanceTo(MYLAPORE));

        rides.pay(ride, PaymentMethod.CASH);
        check("Paying in cash completes the ride", ride.getStatus() == RideStatus.COMPLETED);
        checkThrows("Paying a COMPLETED ride again", InvalidRideStatusException.class,
                () -> rides.pay(ride, PaymentMethod.CASH));
        checkThrows("getRideHistory().add(...)", UnsupportedOperationException.class,
                () -> asha.getRideHistory().add(ride));
        check("End of the day: EarningsService.isBalanced()", w.earningsService().isBalanced());
    }

    private static void cancellations() throws Exception {
        ChennaiWorld w = new ChennaiWorld(LocalDateTime.of(2026, 12, 15, 15, 0));
        RideService rides = w.rideService();
        SimulatedClock clock = w.clock();
        Captain first = onlineCaptain(w, new CabEconomy(plate(), "Dzire"), CHENNAI_CENTRAL);
        onlineCaptain(w, new CabEconomy(plate(), "Amaze"), EGMORE);
        Customer chitra = customer(w, "Chitra", CHENNAI_CENTRAL);

        Ride quick = rides.bookRide(chitra, CHENNAI_CENTRAL, EGMORE, VehicleType.CAB_ECONOMY, 1);
        clock.advanceMinutes(1);
        Money freeFee = rides.cancelByCustomer(quick);
        check("Customer cancels within 2 minutes: fee ₹0", freeFee.isZero() && chitra.getOutstandingFees().isEmpty());

        Ride late = rides.bookRide(chitra, CHENNAI_CENTRAL, EGMORE, VehicleType.CAB_ECONOMY, 1);
        clock.advanceMinutes(4);
        Money lateFee = rides.cancelByCustomer(late);
        check("Customer cancels after 4 minutes: ₹30 waits for the next ride",
                lateFee.equals(Money.of(30)) && chitra.getOutstandingTotal().equals(Money.of(30)));

        Ride next = rides.bookRide(chitra, CHENNAI_CENTRAL, EGMORE, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI);
        Captain leaving = next.getCaptain();
        Captain replacement = rides.cancelByCaptain(next);
        check("Captain cancels after accepting: ride goes back to matching, that captain is excluded",
                replacement != leaving && next.isExcluded(leaving) && next.getStatus() == RideStatus.CAPTAIN_ASSIGNED
                        && leaving.getStatus() == CaptainStatus.AVAILABLE);
        clock.advanceTo(next.getEtaAt());
        rides.captainArrived(next);
        rides.startTrip(next, rides.otpFor(next, chitra));
        clock.advanceTo(next.getExpectedDropAt());
        FareReceipt receipt = rides.reachDestination(next);
        rides.pay(next);
        check("The late fee is billed on the next ride, owed to the captain who lost time, then cleared",
                receipt.previousFees().size() == 1 && receipt.previousFees().get(0).owedTo() == first
                        && chitra.getOutstandingFees().isEmpty());

        Ride otpRide = rides.bookRide(chitra, EGMORE, T_NAGAR, VehicleType.CAB_ECONOMY, 1);
        clock.advanceTo(otpRide.getEtaAt());
        rides.captainArrived(otpRide);
        tryQuietly(() -> rides.startTrip(otpRide, wrongOtp(otpRide, chitra, 1)));
        tryQuietly(() -> rides.startTrip(otpRide, wrongOtp(otpRide, chitra, 2)));
        checkThrows("Third wrong OTP", InvalidOtpException.class,
                () -> rides.startTrip(otpRide, wrongOtp(otpRide, chitra, 3)));
        check("... the ride is CANCELLED with OTP_FAILED, fee ₹0, captain free again",
                otpRide.getStatus() == RideStatus.CANCELLED
                        && otpRide.getCancellationReason() == CancellationReason.OTP_FAILED
                        && otpRide.getCancellationFee().isZero()
                        && otpRide.getCaptain().getStatus() == CaptainStatus.AVAILABLE);
        checkThrows("Rating a cancelled ride", InvalidRideStatusException.class,
                () -> w.ratingService().rateCaptain(otpRide, 4));
        check("Books still balance after fees", w.earningsService().isBalanced());
    }

    // ---------------------------------------------------------------- M6, M7

    private static void paymentsAndMatching() throws Exception {
        Customer wally = new Customer("Wally", "+91 90000 00003", "wally@okhdfcbank", EGMORE);
        wally.topUpWallet(Money.of(50));
        WalletPayment wallet = new WalletPayment(wally);
        checkThrows("Wallet ₹50, fare ₹238.88", InsufficientWalletBalanceException.class,
                () -> wallet.pay(Money.of("238.88")));
        check("... the balance is still ₹50.00 and the payment FAILED",
                wally.getWalletBalance().equals(Money.of(50)) && wallet.status() == PaymentStatus.FAILED);
        checkThrows("A payment object can be used only once", IllegalStateException.class, () -> wallet.pay(Money.of(10)));
        checkThrows("Top-up above ₹10,000", IllegalArgumentException.class, () -> wally.topUpWallet(Money.of(10_001)));

        ChennaiWorld w = new ChennaiWorld(LocalDateTime.of(2026, 12, 15, 15, 0));
        RideService rides = w.rideService();
        SimulatedClock clock = w.clock();
        Captain owing = w.captainService().onboard(new Captain("Owing", "+91 90000 00004", new Auto(plate(), "Ape"),
                EGMORE, Captain.DEFAULT_MAX_TRIP_KM, 0, 0, Money.of(540)));
        owing.verifyKyc();
        owing.goOnline(EGMORE, clock.now());
        Captain clean = onlineCaptain(w, new Auto(plate(), "Bajaj RE"), CHENNAI_CENTRAL);
        Customer dev = customer(w, "Dev", EGMORE);

        Ride cashRide = rides.bookRide(dev, EGMORE, CHENNAI_CENTRAL, VehicleType.AUTO, 1);
        String reason = w.matchingService().ineligibilityReason(owing, cashRide, clock.now());
        check("Captain with ₹540 dues on a cash ride is not eligible",
                cashRide.getCaptain() == clean && reason != null && reason.startsWith("blocked for cash rides"));
        rides.cancelByCustomer(cashRide);

        w.bankOutages().add("okhdfcbank", clock.now(), clock.now().plusHours(1));
        Ride upiRide = rides.bookRide(dev, EGMORE, CHENNAI_CENTRAL, VehicleType.AUTO, 1, PaymentMethod.UPI);
        check("A UPI ride may go to a captain who is blocked for cash", upiRide.getCaptain() == owing);
        clock.advanceTo(upiRide.getEtaAt());
        rides.captainArrived(upiRide);
        rides.startTrip(upiRide, rides.otpFor(upiRide, dev));
        clock.advanceTo(upiRide.getExpectedDropAt());
        rides.reachDestination(upiRide);
        check("UPI during a bank outage leaves the ride PAYMENT_PENDING",
                rides.pay(upiRide).status() == PaymentStatus.FAILED && upiRide.getStatus() == RideStatus.PAYMENT_PENDING);
        checkThrows("Booking while a payment is pending", PaymentPendingException.class,
                () -> rides.bookRide(dev, CHENNAI_CENTRAL, EGMORE, VehicleType.AUTO, 1));
        rides.pay(upiRide, PaymentMethod.CASH);
        check("Retrying with cash completes the ride and the books balance",
                upiRide.getStatus() == RideStatus.COMPLETED && w.earningsService().isBalanced());

        Captain pending = new Captain("Pending", "+91 90000 00005", new Bike(plate(), "Apache"), EGMORE);
        checkThrows("A captain with KYC pending cannot go online", CaptainNotEligibleException.class,
                () -> pending.goOnline(EGMORE, clock.now()));
    }

    // ---------------------------------------------------------------- M9 ratings, notifications

    private static void ratingsAndNotifications() throws Exception {
        NotificationLog log = new NotificationLog();
        SimulatedClock clock = new SimulatedClock(LocalDateTime.of(2026, 12, 15, 9, 0));
        check("SmsNotifier.handles(RIDE_STARTED) is false", !new SmsNotifier(log, clock).handles(RideEvent.RIDE_STARTED));
        PushNotifier push = new PushNotifier(log, clock);
        check("PushNotifier handles every event", Arrays.stream(RideEvent.values()).allMatch(push::handles));

        ChennaiWorld w = new ChennaiWorld(LocalDateTime.of(2026, 12, 15, 9, 0));
        Captain best = rated(w, 2, 10);
        Captain single = rated(w, 1, 5);
        Captain weak = rated(w, 6, 21);
        check("Leaderboard: higher average first, then more ratings",
                w.ratingService().leaderboard().equals(List.of(best, single, weak)));
        check("Flagged captains: average below 4.0 after 5+ ratings", w.ratingService().flaggedCaptains().equals(List.of(weak)));
    }

    // ---------------------------------------------------------------- helpers

    private static Captain onlineCaptain(ChennaiWorld w, Vehicle vehicle, Location at) throws Exception {
        Captain captain = w.captainService().onboard(new Captain("Captain " + vehicle.getModel(), "+91 90000 00010", vehicle, at));
        captain.verifyKyc();
        captain.goOnline(at, w.clock().now());
        return captain;
    }

    private static Customer customer(ChennaiWorld w, String name, Location at) {
        return w.customerService().register(name, "+91 98400 00001", name.toLowerCase() + "@okhdfcbank", at);
    }

    private static Captain rated(ChennaiWorld w, int ratings, int stars) {
        return w.captainService().onboard(new Captain("Rated " + ratings, "+91 90000 00020",
                new Bike(plate(), "Splendor"), EGMORE, Captain.DEFAULT_MAX_TRIP_KM, ratings, stars, Money.ZERO));
    }

    /** A different wrong code for each attempt, never the real OTP. */
    private static String wrongOtp(Ride ride, Customer owner, int attempt) {
        return String.format("%04d", (Integer.parseInt(ride.revealOtpTo(owner)) + 1111 * attempt) % 10_000);
    }

    private static String plate() {
        return String.format("TN-99-ZZ-%04d", ++plateNumber);
    }

    private static void tryQuietly(Step step) {
        try {
            step.run();
        } catch (Exception expected) {
            // a wrong OTP is expected to throw; the check after the loop looks at the result
        }
    }

    private static void check(String name, boolean condition) {
        if (condition) {
            passed++;
        } else {
            failed++;
        }
        System.out.printf("%s  %2d. %s%n", condition ? "PASS" : "FAIL", passed + failed, name);
    }

    private static void checkThrows(String name, Class<? extends Throwable> expected, Step step) {
        try {
            step.run();
            check(name + " -> expected " + expected.getSimpleName() + ", nothing was thrown", false);
        } catch (Throwable t) {
            check(name + " -> " + t.getClass().getSimpleName(), expected.isInstance(t));
        }
    }
}
