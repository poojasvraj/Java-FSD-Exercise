package com.ridehailing.exception;

/** The customer must pay a ride in PAYMENT_PENDING before booking again. */
public class PaymentPendingException extends RideHailingException {
    public PaymentPendingException(String message) {
        super(message);
    }
}
