package com.ridehailing.model.user;

import com.ridehailing.exception.InsufficientWalletBalanceException;
import com.ridehailing.model.common.Location;
import com.ridehailing.model.common.Money;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/** A person who books rides. Holds a wallet, ride history, unpaid fees and the coupons already used. */
public class Customer extends User {
    public static final Money MAX_TOP_UP = Money.of(10_000);

    private static int nextNumber = 1001;

    private final String upiId;
    private Money walletBalance = Money.ZERO;
    private final List<Ride> rideHistory = new ArrayList<>();
    private final List<OutstandingFee> outstandingFees = new ArrayList<>();
    private final Set<String> usedCoupons = new HashSet<>();

    public Customer(String name, String phone, String upiId, Location home) {
        super("CUS-" + nextNumber++, name, phone, home);
        if (upiId == null || !upiId.contains("@")) {
            throw new IllegalArgumentException("A UPI id looks like arun@okhdfcbank: " + upiId);
        }
        this.upiId = upiId;
    }

    @Override
    public String getRole() {
        return "Customer";
    }

    /** The phone's GPS reports a new position. */
    public void updateLocation(Location gps) {
        moveTo(gps);
    }

    public String getUpiId() {
        return upiId;
    }

    /** The bank part of the UPI id: arun@okhdfcbank -> okhdfcbank. */
    public String getBankHandle() {
        return upiId.substring(upiId.indexOf('@') + 1);
    }

    public Money getWalletBalance() {
        return walletBalance;
    }

    public void topUpWallet(Money amount) {
        if (amount.isZero() || amount.isGreaterThan(MAX_TOP_UP)) {
            throw new IllegalArgumentException("A top-up must be more than " + Money.ZERO + " and at most " + MAX_TOP_UP);
        }
        walletBalance = walletBalance.plus(amount);
    }

    /** All or nothing: either the full amount is debited or the balance is untouched. */
    public void debitWallet(Money amount) throws InsufficientWalletBalanceException {
        if (amount.isGreaterThan(walletBalance)) {
            throw new InsufficientWalletBalanceException(walletBalance, amount);
        }
        walletBalance = walletBalance.minus(amount);
    }

    public void recordRide(Ride ride) {
        if (!equals(ride.getCustomer())) {
            throw new IllegalArgumentException(ride.getId() + " belongs to " + ride.getCustomer().getName());
        }
        rideHistory.add(ride);
    }

    public List<Ride> getRideHistory() {
        return Collections.unmodifiableList(rideHistory);
    }

    public Optional<Ride> findActiveRide() {
        return rideHistory.stream().filter(r -> r.getStatus().isActive()).findFirst();
    }

    public Optional<Ride> findUnpaidRide() {
        return rideHistory.stream().filter(r -> r.getStatus() == RideStatus.PAYMENT_PENDING).findFirst();
    }

    public void addOutstandingFee(OutstandingFee fee) {
        outstandingFees.add(fee);
    }

    public List<OutstandingFee> getOutstandingFees() {
        return List.copyOf(outstandingFees);
    }

    public Money getOutstandingTotal() {
        return outstandingFees.stream().map(OutstandingFee::amount).reduce(Money.ZERO, Money::plus);
    }

    /** Called once a ride that carried these fees has been paid. */
    public void clearOutstandingFees(Collection<OutstandingFee> paid) {
        outstandingFees.removeAll(paid);
    }

    public boolean hasUsedCoupon(String code) {
        return usedCoupons.contains(code.toUpperCase(Locale.ROOT));
    }

    public void markCouponUsed(String code) {
        usedCoupons.add(code.toUpperCase(Locale.ROOT));
    }
}
