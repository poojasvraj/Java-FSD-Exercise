package com.ridehailing.exception;

/** Booking rules 2, 5, 6 and 7: trip length, seats, pickup distance, coupon. */
public class InvalidBookingException extends RideHailingException {
    public InvalidBookingException(String message) {
        super(message);
    }
}
