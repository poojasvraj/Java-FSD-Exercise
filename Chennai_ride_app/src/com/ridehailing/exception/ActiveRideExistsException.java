package com.ridehailing.exception;

/** The customer already has a ride that is not finished. */
public class ActiveRideExistsException extends RideHailingException {
    public ActiveRideExistsException(String message) {
        super(message);
    }
}
