package com.ridehailing.notification;

/** Things worth telling a customer or captain about. Important events also go out by SMS. */
public enum RideEvent {
    RIDE_REQUESTED(false),
    CAPTAIN_ASSIGNED(true),
    CAPTAIN_ARRIVED(false),
    RIDE_STARTED(false),
    DESTINATION_CHANGED(false),
    RIDE_ENDED_EARLY(false),
    RIDE_COMPLETED(true),
    PAYMENT_SUCCESS(true),
    PAYMENT_FAILED(true),
    RIDE_CANCELLED(true);

    private final boolean important;

    RideEvent(boolean important) {
        this.important = important;
    }

    public boolean isImportant() {
        return important;
    }
}
