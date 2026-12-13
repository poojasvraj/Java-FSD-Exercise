package com.ridehailing.exception;

/** The captain is on a ride and cannot do this now. */
public class CaptainBusyException extends RideHailingException {
    public CaptainBusyException(String message) {
        super(message);
    }
}
