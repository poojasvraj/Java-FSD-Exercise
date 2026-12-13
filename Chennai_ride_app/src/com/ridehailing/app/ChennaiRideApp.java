package com.ridehailing.app;

import com.ridehailing.exception.CaptainNotEligibleException;
import com.ridehailing.exception.RideHailingException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.Payable;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareEstimate;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.VehicleType;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.RatingService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;

import static com.ridehailing.model.common.ChennaiPlaces.ANNA_NAGAR;
import static com.ridehailing.model.common.ChennaiPlaces.CHENNAI_AIRPORT;
import static com.ridehailing.model.common.ChennaiPlaces.CHENNAI_CENTRAL;
import static com.ridehailing.model.common.ChennaiPlaces.CHROMEPET;
import static com.ridehailing.model.common.ChennaiPlaces.EGMORE;
import static com.ridehailing.model.common.ChennaiPlaces.GUINDY;
import static com.ridehailing.model.common.ChennaiPlaces.KOYAMBEDU;
import static com.ridehailing.model.common.ChennaiPlaces.MAMALLAPURAM;
import static com.ridehailing.model.common.ChennaiPlaces.MARINA_BEACH;
import static com.ridehailing.model.common.ChennaiPlaces.MYLAPORE;
import static com.ridehailing.model.common.ChennaiPlaces.TAMBARAM;
import static com.ridehailing.model.common.ChennaiPlaces.T_NAGAR;
import static com.ridehailing.model.common.ChennaiPlaces.VELACHERY;
import static com.ridehailing.model.common.ChennaiPlaces.ADYAR;

/**
 * One simulated working day in Chennai, start to finish. Every business failure is caught and printed
 * as a friendly message: the program never ends with a stack trace.
 */
public final class ChennaiRideApp {

    @FunctionalInterface
    private interface Step {
        void run() throws RideHailingException;
    }

    private final ChennaiWorld world;
    private final SimulatedClock clock;
    private final RideService rides;

    private ChennaiRideApp(ChennaiWorld world) {
        this.world = world;
        this.clock = world.clock();
        this.rides = world.rideService();
    }

    public static void main(String[] args) {
        new ChennaiRideApp(ChennaiWorld.seeded()).runDay();
    }

    private void runDay() {
        System.out.println("=".repeat(96));
        System.out.println("  CHENNAI RIDE APP - one simulated day, " + clock.now().toLocalDate());
        System.out.println("=".repeat(96));
        scenario("0. Captains start the day", this::openTheDay);
        scenario("1. Fare estimates Egmore -> Tambaram at 9:10 AM, and the booking rules", this::fareEstimates);
        scenario("2. Happy path: Cab Economy Egmore -> Tambaram, paid by wallet", this::happyPath);
        scenario("3. Rejections: the nearest captain only takes short trips", this::rejections);
        scenario("4. Late cancellation: the fee moves to the customer's next ride", this::lateCancellation);
        scenario("5. No-show: the captain waits 5 minutes", this::noShow);
        scenario("6. Wrong OTPs", this::wrongOtp);
        scenario("7. Change destination, and end early", this::changeDestinationAndEndEarly);
        scenario("8. UPI fails during a bank outage, then cash", this::upiFailure);
        scenario("9. Cash dues: a captain crosses " + Money.of(500) + " and is skipped", this::cashDues);
        scenario("10. Night ride at 11:30 PM with coupon FIRSTRIDE", this::nightRide);
        scenario("11. Ratings, leaderboard and flagged captains", this::ratings);
        scenario("12. End-of-day report", this::endOfDayReport);
    }

    // ---------------------------------------------------------------- scenarios

    private void openTheDay() {
        for (Captain c : world.captainService().all()) {
            try {
                c.goOnline(c.getLocation(), clock.now());
                say(String.format("%-20s %-58s online at %s", c.toString(), c.getVehicle(), c.getLocation()));
            } catch (CaptainNotEligibleException e) {
                refused(e);
            }
        }
        LocalDateTime from = at(15, 0);
        world.bankOutages().add("okaxis", from, from.plusHours(1));
        say("Bank notice: okaxis UPI is down from 03:00 PM to 04:00 PM");
    }

    private void fareEstimates() throws RideHailingException {
        waitUntil(9, 10);
        say("Estimates for Egmore -> Tambaram:");
        for (FareEstimate e : rides.fareEstimates(EGMORE, TAMBARAM)) {
            detail(e.toRow());
        }
        Customer arun = world.customer("Arun");
        say("Booking rules (" + arun.getName() + " is at " + arun.getLocation() + "):");
        Location stationGate = EGMORE.pointTowards(CHENNAI_CENTRAL, 0.1, "Egmore station gate");
        expectRefusal(() -> rides.bookRide(arun, MAMALLAPURAM, EGMORE, VehicleType.CAB_ECONOMY, 1));
        expectRefusal(() -> rides.bookRide(arun, EGMORE, stationGate, VehicleType.BIKE, 1));
        expectRefusal(() -> rides.bookRide(arun, EGMORE, TAMBARAM, VehicleType.AUTO, 4));
        expectRefusal(() -> rides.bookRide(arun, T_NAGAR, TAMBARAM, VehicleType.CAB_ECONOMY, 1));
        expectRefusal(() -> rides.bookRide(arun, EGMORE, TAMBARAM, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI, "FREERIDE"));
    }

    private void happyPath() throws RideHailingException {
        Customer arun = world.customer("Arun");
        say(arun.getName() + "'s wallet: " + arun.getWalletBalance());
        Ride ride = book(arun, EGMORE, TAMBARAM, VehicleType.CAB_ECONOMY, 2, PaymentMethod.WALLET, null);
        expectRefusal(() -> rides.bookRide(arun, EGMORE, CHENNAI_CENTRAL, VehicleType.AUTO, 1));
        pickUp(ride);
        clock.advanceMinutes(2);
        startWithOtp(ride);
        dropOff(ride, true);
        pay(ride, PaymentMethod.WALLET);
        say("Timeline of " + ride.getId() + ":");
        System.out.println(ride.timelineAsText());
        say("Messages " + arun.getName() + " received (push for all, SMS for important, WhatsApp bonus):");
        System.out.println(world.notificationLog().textFor(arun));
    }

    private void rejections() throws RideHailingException {
        waitUntil(10, 20);
        Ride ride = book(world.customer("Priya"), T_NAGAR, TAMBARAM, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI, null);
        pickUp(ride);
        startWithOtp(ride);
        dropOff(ride, false);
        pay(ride, PaymentMethod.UPI);
    }

    private void lateCancellation() throws RideHailingException {
        waitUntil(11, 40);
        Customer karthik = world.customer("Karthik");
        Ride quick = book(karthik, KOYAMBEDU, ANNA_NAGAR, VehicleType.AUTO, 1, PaymentMethod.CASH, null);
        clock.advanceMinutes(1);
        say(karthik.getName() + " cancels " + quick.getId() + " 1 min after assignment: fee " + rides.cancelByCustomer(quick));
        Ride late = book(karthik, KOYAMBEDU, ANNA_NAGAR, VehicleType.AUTO, 1, PaymentMethod.CASH, null);
        clock.advanceMinutes(4);
        say(karthik.getName() + " cancels " + late.getId() + " 4 min after assignment: fee " + rides.cancelByCustomer(late));
        say(karthik.getName() + " now owes " + karthik.getOutstandingFees() + ", charged on his next paid ride");
    }

    private void noShow() throws RideHailingException {
        waitUntil(12, 0);
        Customer meena = world.customer("Meena");
        Ride ride = book(meena, MYLAPORE, MARINA_BEACH, VehicleType.BIKE, 1, PaymentMethod.UPI, null);
        pickUp(ride);
        clock.advanceMinutes(3);
        expectRefusal(() -> rides.reportNoShow(ride));
        clock.advanceMinutes(2);
        say(ride.getCaptain().getName() + " reports a no-show after 5 min: fee " + rides.reportNoShow(ride));
        say(meena.getName() + " now owes " + meena.getOutstandingFees());
    }

    private void wrongOtp() throws RideHailingException {
        waitUntil(12, 30);
        Customer lakshmi = world.customer("Lakshmi");
        Ride ride = book(lakshmi, VELACHERY, CHENNAI_AIRPORT, VehicleType.CAB_PREMIUM, 3, PaymentMethod.UPI, null);
        pickUp(ride);
        String otp = rides.otpFor(ride, lakshmi);
        try {
            rides.otpFor(ride, world.customer("Priya"));
        } catch (IllegalArgumentException e) {
            say("x Priya asks for the OTP: " + e.getMessage());
        }
        expectRefusal(() -> rides.startTrip(ride, wrongOtp(otp, 1)));
        expectRefusal(() -> rides.startTrip(ride, wrongOtp(otp, 2)));
        rides.startTrip(ride, otp);
        say("Third try with " + otp + ": trip started");
        dropOff(ride, false);
        pay(ride, PaymentMethod.UPI);

        waitUntil(13, 0);
        Ride second = book(world.customer("Priya"), TAMBARAM, CHROMEPET, VehicleType.CAB_ECONOMY, 1, PaymentMethod.CASH, null);
        pickUp(second);
        String secondOtp = rides.otpFor(second, second.getCustomer());
        for (int attempt = 1; attempt <= 3; attempt++) {
            int n = attempt;
            expectRefusal(() -> rides.startTrip(second, wrongOtp(secondOtp, n)));
        }
        say(second.getId() + " is " + second.getStatus() + " (" + second.getCancellationReason()
                + ", fee " + second.getCancellationFee() + "); " + second.getCaptain().getName() + " is "
                + second.getCaptain().getStatus().getLabel().toLowerCase(Locale.ROOT) + " again");
    }

    private void changeDestinationAndEndEarly() throws RideHailingException {
        waitUntil(13, 10);
        Ride ride = book(world.customer("Arun"), TAMBARAM, CHROMEPET, VehicleType.CAB_ECONOMY, 1, PaymentMethod.WALLET, null);
        pickUp(ride);
        startWithOtp(ride);
        clock.advanceMinutes(halfOfTrip(ride));
        rides.changeDestination(ride, CHENNAI_AIRPORT);
        say("Destination changed to " + CHENNAI_AIRPORT + " from " + ride.getRoute().get(1)
                + ", new drop time " + SimulatedClock.format(ride.getExpectedDropAt()));
        expectRefusal(() -> rides.changeDestination(ride, GUINDY));
        dropOff(ride, true);
        pay(ride, PaymentMethod.WALLET);

        waitUntil(13, 40);
        Ride early = book(world.customer("Priya"), TAMBARAM, GUINDY, VehicleType.CAB_ECONOMY, 1, PaymentMethod.UPI, null);
        pickUp(early);
        startWithOtp(early);
        clock.advanceMinutes(Duration.between(early.getStartedAt(), early.getExpectedDropAt()).toMinutes() * 2 / 5);
        FareReceipt receipt = rides.endEarly(early);
        say("Priya ends " + early.getId() + " early at " + early.getDrop() + " after "
                + String.format(Locale.ROOT, "%.2f", early.actualDistanceKm()) + " km instead of "
                + Location.km(early.getEstimate().distanceKm()));
        System.out.print(receipt.toText());
        pay(early, PaymentMethod.UPI);
    }

    private void upiFailure() throws RideHailingException {
        waitUntil(15, 10);
        Customer meena = world.customer("Meena");
        say(meena.getName() + " still owes " + meena.getOutstandingFees());
        Ride ride = book(meena, MYLAPORE, T_NAGAR, VehicleType.AUTO, 2, PaymentMethod.UPI, null);
        pickUp(ride);
        startWithOtp(ride);
        dropOff(ride, true);
        pay(ride, PaymentMethod.UPI);
        expectRefusal(() -> rides.bookRide(meena, T_NAGAR, MYLAPORE, VehicleType.AUTO, 1));
        say(meena.getName() + " retries with cash");
        pay(ride, PaymentMethod.CASH);
        expectRefusal(() -> rides.pay(ride, PaymentMethod.CASH));
        say(meena.getName() + "'s outstanding fees now: " + meena.getOutstandingFees());
    }

    private void cashDues() throws RideHailingException {
        waitUntil(16, 0);
        Customer karthik = world.customer("Karthik");
        Captain murugan = world.captain("Murugan");
        say(murugan + " owes the platform " + murugan.getDuesOwed());
        Ride ride = book(karthik, KOYAMBEDU, EGMORE, VehicleType.AUTO, 1, PaymentMethod.CASH, null);
        pickUp(ride);
        startWithOtp(ride);
        dropOff(ride, true);
        pay(ride, PaymentMethod.CASH);
        say(murugan.getName() + " kept the cash and now owes " + murugan.getDuesOwed()
                + (murugan.isBlockedForCash() ? " -> blocked for cash rides" : ""));

        waitUntil(16, 30);
        Ride next = book(karthik, EGMORE, CHENNAI_CENTRAL, VehicleType.AUTO, 1, PaymentMethod.CASH, null);
        pickUp(next);
        startWithOtp(next);
        dropOff(next, false);
        pay(next, PaymentMethod.CASH);
        say(murugan.getName() + " settles " + murugan.settleDues() + "; blocked for cash now: " + murugan.isBlockedForCash());
    }

    private void nightRide() throws RideHailingException {
        waitUntil(23, 30);
        Customer lakshmi = world.customer("Lakshmi");
        Ride ride = book(lakshmi, CHENNAI_AIRPORT, VELACHERY, VehicleType.CAB_PREMIUM, 2, PaymentMethod.UPI, "FIRSTRIDE");
        pickUp(ride);
        clock.advanceMinutes(4);
        startWithOtp(ride);
        dropOff(ride, true);
        pay(ride, PaymentMethod.UPI);
        expectRefusal(() -> rides.bookRide(lakshmi, VELACHERY, ADYAR, VehicleType.CAB_PREMIUM, 1, PaymentMethod.UPI, "FIRSTRIDE"));
    }

    private void ratings() throws RideHailingException {
        RatingService ratingService = world.ratingService();
        List<Ride> completed = rides.rides().stream().filter(r -> r.getStatus() == RideStatus.COMPLETED).toList();
        int[] captainStars = {5, 4, 5, 4, 5, 4, 3, 5, 4, 5};
        for (int i = 0; i < completed.size(); i++) {
            Ride ride = completed.get(i);
            int stars = captainStars[i % captainStars.length];
            ratingService.rateCaptain(ride, stars);
            ratingService.rateCustomer(ride, 5);
            say(ride.getId() + ": " + ride.getCustomer().getName() + " gives " + ride.getCaptain().getName()
                    + " " + stars + " stars, " + ride.getCaptain().getName() + " gives 5 stars back");
        }
        expectRefusal(() -> ratingService.rateCaptain(completed.get(0), 1));
        Ride cancelled = rides.rides().stream().filter(r -> r.getStatus() == RideStatus.CANCELLED).findFirst().orElseThrow();
        expectRefusal(() -> ratingService.rateCaptain(cancelled, 5));

        say("Leaderboard:");
        int rank = 1;
        for (Captain c : ratingService.leaderboard()) {
            detail(String.format(Locale.ROOT, "%2d. %-20s %.2f stars from %3d ratings, accepts %3d%% of offers",
                    rank++, c, c.getAverageRating(), c.getRatingCount(), c.getAcceptanceRate()));
        }
        say("Flagged captains (average below 4.0 after 5+ ratings):");
        ratingService.flaggedCaptains().forEach(c -> detail(String.format(Locale.ROOT, "%s  %.2f stars",
                c, c.getAverageRating())));
    }

    private void endOfDayReport() {
        EarningsService earnings = world.earningsService();
        long completed = rides.rides().stream().filter(r -> r.getStatus() == RideStatus.COMPLETED).count();
        long cancelled = rides.rides().stream().filter(r -> r.getStatus() == RideStatus.CANCELLED).count();
        say(rides.rides().size() + " rides booked: " + completed + " completed, " + cancelled + " cancelled, "
                + world.notificationLog().size() + " notifications sent");
        System.out.print(earnings.report(world.captainService().all(), clock.now().toLocalDate()));
    }

    // ---------------------------------------------------------------- ride steps

    private Ride book(Customer customer, Location from, Location to, VehicleType type, int passengers,
                      PaymentMethod method, String coupon) throws RideHailingException {
        Ride ride = rides.bookRide(customer, from, to, type, passengers, method, coupon);
        say(customer.getName() + " books " + ride.getId() + ": " + type + " " + from + " -> " + to + ", "
                + Location.km(ride.getEstimate().distanceKm()) + ", estimate " + ride.getEstimate().fare()
                + " + GST, surge " + ride.getSurge().toPlainString() + "x, " + method
                + (coupon == null ? "" : ", coupon " + coupon));
        ride.getOfferLog().forEach(this::detail);
        return ride;
    }

    private void pickUp(Ride ride) throws RideHailingException {
        clock.advanceTo(ride.getEtaAt());
        rides.captainArrived(ride);
        say(ride.getCaptain().getName() + " has arrived at " + ride.getPickup());
    }

    private void startWithOtp(Ride ride) throws RideHailingException {
        String otp = rides.otpFor(ride, ride.getCustomer());
        rides.startTrip(ride, otp);
        say(ride.getCustomer().getName() + " reads out OTP " + otp + ", trip started, drop expected at "
                + SimulatedClock.format(ride.getExpectedDropAt()));
    }

    private void dropOff(Ride ride, boolean printReceipt) throws RideHailingException {
        clock.advanceTo(ride.getExpectedDropAt());
        FareReceipt receipt = rides.reachDestination(ride);
        say("Reached " + ride.getDrop() + ": " + String.format(Locale.ROOT, "%.2f", ride.actualDistanceKm())
                + " km in " + ride.tripMinutes() + " min, total " + receipt.total());
        if (printReceipt) {
            System.out.print(receipt.toText());
        }
    }

    private void pay(Ride ride, PaymentMethod method) throws RideHailingException {
        Payable payment = rides.pay(ride, method);
        say(method + " payment " + payment.status() + ": " + payment.resultMessage() + " -> " + ride.getStatus());
    }

    // ---------------------------------------------------------------- printing and time helpers

    private void scenario(String title, Step step) {
        System.out.println();
        System.out.println("-".repeat(96));
        System.out.println(title);
        System.out.println("-".repeat(96));
        try {
            step.run();
        } catch (RideHailingException e) {
            say("Unexpected: " + e.getMessage());
        }
    }

    private void expectRefusal(Step step) {
        try {
            step.run();
            say("!! expected a refusal, but it was allowed");
        } catch (RideHailingException e) {
            refused(e);
        }
    }

    private void refused(RideHailingException e) {
        say("x " + e.getClass().getSimpleName() + ": " + e.getMessage());
    }

    private void say(String text) {
        System.out.println(clock + "  " + text);
    }

    private void detail(String text) {
        System.out.println("            " + text);
    }

    private LocalDateTime at(int hour, int minute) {
        return clock.now().toLocalDate().atTime(hour, minute);
    }

    private void waitUntil(int hour, int minute) {
        LocalDateTime target = at(hour, minute);
        if (clock.now().isBefore(target)) {
            clock.advanceTo(target);
        }
    }

    private static long halfOfTrip(Ride ride) {
        return Duration.between(ride.getStartedAt(), ride.getExpectedDropAt()).toMinutes() / 2;
    }

    /** A different 4-digit code each time, never the real one. */
    private static String wrongOtp(String otp, int attempt) {
        return String.format("%04d", (Integer.parseInt(otp) + 1111 * attempt) % 10_000);
    }
}
