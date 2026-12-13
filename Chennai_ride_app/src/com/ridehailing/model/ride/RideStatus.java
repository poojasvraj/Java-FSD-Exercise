package com.ridehailing.model.ride;

/**
 * REQUESTED -> CAPTAIN_ASSIGNED -> CAPTAIN_ARRIVED -> IN_PROGRESS -> COMPLETED (or PAYMENT_PENDING -> COMPLETED).
 * REQUESTED, CAPTAIN_ASSIGNED and CAPTAIN_ARRIVED can also go to CANCELLED.
 */
public enum RideStatus {
    REQUESTED("Searching for a captain", true),
    CAPTAIN_ASSIGNED("Captain on the way", true),
    CAPTAIN_ARRIVED("Captain at pickup", true),
    IN_PROGRESS("Trip in progress", true),
    PAYMENT_PENDING("Payment pending", false),
    COMPLETED("Completed", false),
    CANCELLED("Cancelled", false);

    private final String label;
    private final boolean active;

    RideStatus(String label, boolean active) {
        this.label = label;
        this.active = active;
    }

    public String getLabel() {
        return label;
    }

    public boolean isActive() {
        return active;
    }

    /** A trip that has started can no longer be cancelled; it can only end. */
    public boolean canBeCancelled() {
        return this == REQUESTED || this == CAPTAIN_ASSIGNED || this == CAPTAIN_ARRIVED;
    }
}
