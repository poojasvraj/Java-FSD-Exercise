package com.ridehailing.exception;

/**
 * Root of every business failure (no captain, wrong OTP, low wallet ...). It is checked on purpose:
 * the compiler forces each caller to decide what to tell the customer or captain.
 * Programming mistakes (negative money, a malformed number plate) use the JDK's unchecked
 * IllegalArgumentException / IllegalStateException instead.
 */
public class RideHailingException extends Exception {
    public RideHailingException(String message) {
        super(message);
    }
}
