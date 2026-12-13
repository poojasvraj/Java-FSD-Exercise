package com.ridehailing.exception;

/** Nobody eligible was left, or three captains rejected the trip. */
public class NoCaptainAvailableException extends RideHailingException {
    public NoCaptainAvailableException(String message) {
        super(message);
    }
}
