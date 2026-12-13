package com.ridehailing.service;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.common.PlatformRules;
import com.ridehailing.model.payment.PaymentMethod;
import com.ridehailing.model.ride.FareReceipt;
import com.ridehailing.model.ride.OutstandingFee;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.ride.RideStatus;
import com.ridehailing.model.user.Captain;

import java.time.LocalDate;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Splits every paid ride between captains, the platform (20% commission) and the government (GST),
 * and keeps per-captain, per-day records. The books must always balance to the paisa.
 */
public class EarningsService {

    /** One captain's takings for one day. */
    public static final class DayEarnings {
        private final Captain captain;
        private final LocalDate date;
        private int rides;
        private Money rideEarnings = Money.ZERO;
        private Money feeEarnings = Money.ZERO;
        private Money cashCollected = Money.ZERO;

        private DayEarnings(Captain captain, LocalDate date) {
            this.captain = captain;
            this.date = date;
        }

        public Captain getCaptain() { return captain; }
        public LocalDate getDate() { return date; }
        public int getRides() { return rides; }
        public Money getRideEarnings() { return rideEarnings; }
        public Money getFeeEarnings() { return feeEarnings; }
        public Money getCashCollected() { return cashCollected; }

        public Money getTotal() {
            return rideEarnings.plus(feeEarnings);
        }
    }

    /** Who gets what from one receipt. addedDues is what a cash-collecting captain now owes the platform. */
    public record Split(Money rideCaptainShare, Money rideCommission, Money feeCaptainShares,
                        Money feeCommission, Money gst, Money addedDues) {
        public Money total() {
            return rideCaptainShare.plus(rideCommission).plus(feeCaptainShares).plus(feeCommission).plus(gst);
        }
    }

    private final Map<Captain, Map<LocalDate, DayEarnings>> earnings = new LinkedHashMap<>();
    private Money paidByCustomers = Money.ZERO;
    private Money captainEarnings = Money.ZERO;
    private Money commission = Money.ZERO;
    private Money gst = Money.ZERO;
    private Money cashCollected = Money.ZERO;
    private Money digitalCollected = Money.ZERO;

    /** Pure calculation of Worked Example 3: nothing is recorded. */
    public Split split(FareReceipt receipt, Captain rideCaptain, boolean paidInCash) {
        Money rideCommission = receipt.rideAmount().percent(PlatformRules.COMMISSION_PERCENT);
        Money rideShare = receipt.rideAmount().minus(rideCommission);
        Money feeShares = Money.ZERO;
        Money feeCommission = Money.ZERO;
        Money keptByRideCaptain = rideShare;
        for (OutstandingFee fee : receipt.previousFees()) {
            Money cut = fee.amount().percent(PlatformRules.COMMISSION_PERCENT);
            Money share = fee.amount().minus(cut);
            feeShares = feeShares.plus(share);
            feeCommission = feeCommission.plus(cut);
            if (fee.owedTo().equals(rideCaptain)) {
                keptByRideCaptain = keptByRideCaptain.plus(share);
            }
        }
        Money dues = paidInCash ? receipt.total().minus(keptByRideCaptain) : Money.ZERO;
        return new Split(rideShare, rideCommission, feeShares, feeCommission, receipt.gst(), dues);
    }

    /** Books a COMPLETED ride. Cash: the captain keeps the cash and owes the platform everything that is not theirs. */
    public Split record(Ride ride) {
        if (ride.getStatus() != RideStatus.COMPLETED) {
            throw new IllegalStateException(ride.getId() + " is not completed");
        }
        FareReceipt receipt = ride.getReceipt();
        Captain captain = ride.getCaptain();
        LocalDate day = ride.getCompletedAt().toLocalDate();
        boolean cash = ride.getPaidWith() == PaymentMethod.CASH;
        Split split = split(receipt, captain, cash);

        DayEarnings rideDay = day(captain, day);
        rideDay.rides++;
        rideDay.rideEarnings = rideDay.rideEarnings.plus(split.rideCaptainShare());
        for (OutstandingFee fee : receipt.previousFees()) {
            DayEarnings feeDay = day(fee.owedTo(), day);
            feeDay.feeEarnings = feeDay.feeEarnings.plus(fee.amount().minus(fee.amount().percent(PlatformRules.COMMISSION_PERCENT)));
        }

        Money total = receipt.total();
        if (cash) {
            cashCollected = cashCollected.plus(total);
            rideDay.cashCollected = rideDay.cashCollected.plus(total);
            captain.addDues(split.addedDues());
        } else {
            digitalCollected = digitalCollected.plus(total);
        }
        paidByCustomers = paidByCustomers.plus(total);
        captainEarnings = captainEarnings.plus(split.rideCaptainShare()).plus(split.feeCaptainShares());
        commission = commission.plus(split.rideCommission()).plus(split.feeCommission());
        gst = gst.plus(split.gst());
        return split;
    }

    private DayEarnings day(Captain captain, LocalDate date) {
        return earnings.computeIfAbsent(captain, c -> new LinkedHashMap<>())
                .computeIfAbsent(date, d -> new DayEarnings(captain, d));
    }

    public DayEarnings dayOf(Captain captain, LocalDate date) {
        Map<LocalDate, DayEarnings> days = earnings.get(captain);
        return days == null ? null : days.get(date);
    }

    /** paid = captain earnings + commission + GST, and paid = cash + digital. */
    public boolean isBalanced() {
        return paidByCustomers.equals(captainEarnings.plus(commission).plus(gst))
                && paidByCustomers.equals(cashCollected.plus(digitalCollected));
    }

    public Money getPaidByCustomers() { return paidByCustomers; }
    public Money getCaptainEarnings() { return captainEarnings; }
    public Money getCommission() { return commission; }
    public Money getGst() { return gst; }
    public Money getCashCollected() { return cashCollected; }
    public Money getDigitalCollected() { return digitalCollected; }

    public String report(Collection<Captain> captains, LocalDate date) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.format("  %-18s %5s %12s %10s %12s %12s %9s%n",
                "Captain", "Rides", "Ride share", "Fee share", "Cash taken", "Dues owed", "Accepted"));
        for (Captain c : captains) {
            DayEarnings d = Objects.requireNonNullElse(dayOf(c, date), new DayEarnings(c, date));
            sb.append(String.format(Locale.ROOT, "  %-18s %5d %12s %10s %12s %12s %8d%%%n",
                    c.getId() + " " + c.getName(), d.rides, d.rideEarnings, d.feeEarnings, d.cashCollected,
                    c.getDuesOwed(), c.getAcceptanceRate()));
        }
        sb.append(String.format("%n  Paid by customers  %s%n", paidByCustomers));
        sb.append(String.format("    = captains %s + commission %s + GST %s%n", captainEarnings, commission, gst));
        sb.append(String.format("    = cash %s + digital (UPI, wallet) %s%n", cashCollected, digitalCollected));
        sb.append(String.format("  Books balanced: %s%n", isBalanced() ? "YES" : "NO"));
        return sb.toString();
    }
}
