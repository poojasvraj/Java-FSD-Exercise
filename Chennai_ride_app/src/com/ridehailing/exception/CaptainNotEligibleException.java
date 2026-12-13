package com.ridehailing.exception;

/** The captain cannot go online (KYC pending or already online). */
public class CaptainNotEligibleException extends RideHailingException {
    public CaptainNotEligibleException(String message) {
        super(message);
    }
}
