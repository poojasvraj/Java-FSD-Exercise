package com.ridehailing.model.ride;

import com.ridehailing.model.common.Money;
import com.ridehailing.model.user.Captain;

import java.util.Objects;

/**
 * A cancellation or no-show fee the customer has not paid yet. It is added to their next paid ride,
 * and the money goes to the captain who lost their time (owedTo), not the captain of that next ride.
 */
public record OutstandingFee(String rideId, Captain owedTo, Money amount, CancellationReason reason) {
    public OutstandingFee {
        Objects.requireNonNull(rideId, "rideId");
        Objects.requireNonNull(owedTo, "owedTo");
        Objects.requireNonNull(reason, "reason");
        if (amount == null || amount.isZero()) {
            throw new IllegalArgumentException("An outstanding fee must be more than zero");
        }
    }

    @Override
    public String toString() {
        return amount + " from " + rideId + " (" + reason.getLabel() + ", owed to " + owedTo.getName() + ")";
    }
}
