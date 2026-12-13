package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;

import java.util.Objects;

/** The captain collects cash. Always succeeds, so pay() declares no checked exception at all. */
public final class CashPayment extends OneTimePayment {
    private final Captain collector;

    public CashPayment(Captain collector) {
        super(PaymentMethod.CASH);
        this.collector = Objects.requireNonNull(collector, "collector");
    }

    @Override
    public PaymentStatus pay(Money amount) {
        startAttempt(amount);
        return succeed(amount + " collected in cash by " + collector.getName());
    }
}
