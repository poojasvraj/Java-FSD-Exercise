package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Customer;

import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Random;

/**
 * Pays from the customer's bank by UPI. A bank outage is an expected result, not an error, so it returns
 * FAILED and pay() declares no checked exception (narrower than Payable.pay()).
 */
public final class UpiPayment extends OneTimePayment {
    private static final long TWELVE_DIGITS = 1_000_000_000_000L;

    private final Customer payer;
    private final BankOutageSchedule outages;
    private final LocalDateTime at;
    private final Random random;

    public UpiPayment(Customer payer, BankOutageSchedule outages, LocalDateTime at, Random random) {
        super(PaymentMethod.UPI);
        this.payer = Objects.requireNonNull(payer, "payer");
        this.outages = Objects.requireNonNull(outages, "outages");
        this.at = Objects.requireNonNull(at, "at");
        this.random = Objects.requireNonNull(random, "random");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        startAttempt(amount);
        String bank = payer.getBankHandle();
        if (outages.isDown(bank, at)) {
            return fail("bank " + bank + " is down, " + amount + " not debited");
        }
        String reference = String.format("%012d", Math.floorMod(random.nextLong(), TWELVE_DIGITS));
        return succeed(amount + " paid by UPI from " + payer.getUpiId() + ", ref " + reference);
    }
}
