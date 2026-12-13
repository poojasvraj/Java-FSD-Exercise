package com.ridehailing.model.payment;

import com.ridehailing.model.common.Money;

import java.util.Objects;

/** Shared bookkeeping for the three payment kinds: each payment object can be used only once. */
public abstract class OneTimePayment implements Payable {
    private final PaymentMethod method;
    private PaymentStatus status = PaymentStatus.NOT_ATTEMPTED;
    private String resultMessage = "Not attempted yet";

    protected OneTimePayment(PaymentMethod method) {
        this.method = Objects.requireNonNull(method, "method");
    }

    protected final void startAttempt(Money amount) {
        Objects.requireNonNull(amount, "amount");
        if (status != PaymentStatus.NOT_ATTEMPTED) {
            throw new IllegalStateException("This " + method + " payment was already used; create a new one");
        }
    }

    protected final PaymentStatus succeed(String message) {
        status = PaymentStatus.SUCCESS;
        resultMessage = message;
        return status;
    }

    protected final PaymentStatus fail(String message) {
        status = PaymentStatus.FAILED;
        resultMessage = message;
        return status;
    }

    @Override
    public final PaymentMethod method() {
        return method;
    }

    @Override
    public final PaymentStatus status() {
        return status;
    }

    @Override
    public final String resultMessage() {
        return resultMessage;
    }
}
