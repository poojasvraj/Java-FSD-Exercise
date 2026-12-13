package com.ridehailing.exception;

/** The captain entered the wrong OTP. After the third wrong attempt the ride is cancelled. */
public class InvalidOtpException extends RideHailingException {
    private final int attemptsLeft;

    public InvalidOtpException(String rideId, int attemptsLeft) {
        super(attemptsLeft > 0
                ? "Wrong OTP for " + rideId + ", " + attemptsLeft + " attempt(s) left"
                : "Wrong OTP for " + rideId + " three times, so the ride is cancelled (no fee)");
        this.attemptsLeft = attemptsLeft;
    }

    public int getAttemptsLeft() {
        return attemptsLeft;
    }
}
