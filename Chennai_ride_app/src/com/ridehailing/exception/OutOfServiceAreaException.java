package com.ridehailing.exception;

/** Pickup or drop outside Chennai Metro. */
public class OutOfServiceAreaException extends RideHailingException {
    public OutOfServiceAreaException(String message) {
        super(message);
    }
}
