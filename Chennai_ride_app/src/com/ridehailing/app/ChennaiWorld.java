package com.ridehailing.app;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.payment.BankOutageSchedule;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.Customer;
import com.ridehailing.model.vehicle.Auto;
import com.ridehailing.model.vehicle.Bike;
import com.ridehailing.model.vehicle.CabEconomy;
import com.ridehailing.model.vehicle.CabPremium;
import com.ridehailing.notification.NotificationLog;
import com.ridehailing.notification.Notifier;
import com.ridehailing.notification.PushNotifier;
import com.ridehailing.notification.SmsNotifier;
import com.ridehailing.notification.WhatsAppNotifier;
import com.ridehailing.service.CaptainService;
import com.ridehailing.service.CustomerService;
import com.ridehailing.service.EarningsService;
import com.ridehailing.service.FareService;
import com.ridehailing.service.MatchingService;
import com.ridehailing.service.PaymentService;
import com.ridehailing.service.RatingService;
import com.ridehailing.service.RideService;
import com.ridehailing.time.SimulatedClock;

import java.time.LocalDateTime;
import java.util.List;

import static com.ridehailing.model.common.ChennaiPlaces.ADYAR;
import static com.ridehailing.model.common.ChennaiPlaces.ANNA_NAGAR;
import static com.ridehailing.model.common.ChennaiPlaces.CHENNAI_CENTRAL;
import static com.ridehailing.model.common.ChennaiPlaces.EGMORE;
import static com.ridehailing.model.common.ChennaiPlaces.GUINDY;
import static com.ridehailing.model.common.ChennaiPlaces.KOYAMBEDU;
import static com.ridehailing.model.common.ChennaiPlaces.MYLAPORE;
import static com.ridehailing.model.common.ChennaiPlaces.T_NAGAR;
import static com.ridehailing.model.common.ChennaiPlaces.VELACHERY;

/** Wires all services together and, for the simulated day, seeds the customers and captains. */
public final class ChennaiWorld {
    public static final LocalDateTime DAY_START = LocalDateTime.of(2026, 12, 14, 8, 30);

    private final SimulatedClock clock;
    private final NotificationLog notificationLog = new NotificationLog();
    private final BankOutageSchedule bankOutages = new BankOutageSchedule();
    private final CustomerService customerService = new CustomerService();
    private final CaptainService captainService = new CaptainService();
    private final FareService fareService = new FareService();
    private final EarningsService earningsService = new EarningsService();
    private final MatchingService matchingService;
    private final PaymentService paymentService;
    private final RatingService ratingService;
    private final RideService rideService;

    /** An empty city: services only, no people. SelfCheck builds its own small worlds this way. */
    public ChennaiWorld(LocalDateTime start) {
        clock = new SimulatedClock(start);
        matchingService = new MatchingService(captainService, clock);
        paymentService = new PaymentService(bankOutages, 2026L);
        ratingService = new RatingService(captainService);
        // WhatsAppNotifier is just one more list entry: RideService did not change to support it.
        List<Notifier> notifiers = List.of(
                new PushNotifier(notificationLog, clock),
                new SmsNotifier(notificationLog, clock),
                new WhatsAppNotifier(notificationLog, clock));
        rideService = new RideService(clock, captainService, fareService, matchingService, paymentService,
                earningsService, notifiers, 7L);
    }

    /** Chennai at 8:30 AM: 5 customers and 9 captains (one with KYC pending, one with high cash dues, one for short trips only). */
    public static ChennaiWorld seeded() {
        ChennaiWorld world = new ChennaiWorld(DAY_START);
        world.seedCustomers();
        world.seedCaptains();
        return world;
    }

    private void seedCustomers() {
        customerService.register("Arun Kumar", "+91 98401 23456", "arun@okhdfcbank", EGMORE).topUpWallet(Money.of(2000));
        customerService.register("Priya Raman", "+91 98402 34567", "priya@oksbi", T_NAGAR);
        customerService.register("Karthik Subramanian", "+91 98403 45678", "karthik@okicici", KOYAMBEDU);
        customerService.register("Meena Sundaram", "+91 98404 56789", "meena@okaxis", MYLAPORE);
        customerService.register("Lakshmi Narayanan", "+91 98405 67890", "lakshmi@okicici", VELACHERY).topUpWallet(Money.of(500));
    }

    private void seedCaptains() {
        captainService.onboard(new Captain("Ravi", "+91 94440 11111",
                new Bike("TN-09-AB-1234", "Hero Splendor", "Black"), T_NAGAR));
        captainService.onboard(new Captain("Suresh", "+91 94440 22222",
                new Bike("TN-10-CD-5678", "TVS Apache", "Red"), EGMORE));
        captainService.onboard(new Captain("Murugan", "+91 94440 33333",
                new Auto("TN-02-AU-4321", "Bajaj RE", "Yellow"), KOYAMBEDU,
                Captain.DEFAULT_MAX_TRIP_KM, 40, 180, Money.of(470)));
        captainService.onboard(new Captain("Senthil", "+91 94440 44444",
                new Auto("TN-07-BX-8765", "Piaggio Ape", "Green"), CHENNAI_CENTRAL,
                Captain.DEFAULT_MAX_TRIP_KM, 8, 28, Money.ZERO));
        captainService.onboard(new Captain("Ganesh", "+91 94440 55555",
                new CabEconomy("TN-09-CE-1111", "Maruti Dzire"), CHENNAI_CENTRAL));
        captainService.onboard(new Captain("Vijay", "+91 94440 66666",
                new CabEconomy("TN-22-E-2222", "Hyundai Aura", "Silver"), T_NAGAR, 12));
        captainService.onboard(new Captain("Anand", "+91 94440 77777",
                new CabEconomy("TN-12-AN-3333", "Honda Amaze", "Blue"), GUINDY));
        captainService.onboard(new Captain("Balaji", "+91 94440 88888",
                new CabPremium("TN-01-P-9999", "Toyota Innova Crysta", "Grey"), ANNA_NAGAR));
        captainService.onboard(new Captain("Prakash", "+91 94440 99999",
                new CabPremium("TN-14-PR-7777", "Kia Carens"), ADYAR));
        captainService.all().stream().filter(c -> !c.getName().equals("Suresh")).forEach(Captain::verifyKyc);
    }

    public Customer customer(String firstName) {
        return customerService.all().stream().filter(c -> c.getName().startsWith(firstName)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No customer " + firstName));
    }

    public Captain captain(String name) {
        return captainService.all().stream().filter(c -> c.getName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No captain " + name));
    }

    public SimulatedClock clock() { return clock; }
    public NotificationLog notificationLog() { return notificationLog; }
    public BankOutageSchedule bankOutages() { return bankOutages; }
    public CustomerService customerService() { return customerService; }
    public CaptainService captainService() { return captainService; }
    public FareService fareService() { return fareService; }
    public EarningsService earningsService() { return earningsService; }
    public MatchingService matchingService() { return matchingService; }
    public PaymentService paymentService() { return paymentService; }
    public RatingService ratingService() { return ratingService; }
    public RideService rideService() { return rideService; }
}
