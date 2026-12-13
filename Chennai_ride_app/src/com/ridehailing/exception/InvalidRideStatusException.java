package com.ridehailing.exception;

/** An illegal move in the ride life cycle (for example start() while CAPTAIN_ASSIGNED). */
public class InvalidRideStatusException extends RideHailingException {
    public InvalidRideStatusException(String message) {
        super(message);
    }
}
