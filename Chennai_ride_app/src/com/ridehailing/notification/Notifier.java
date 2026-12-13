package com.ridehailing.notification;

import com.ridehailing.model.user.User;

/** A channel that can reach a user. RideService loops over a List<Notifier> and never asks which kind it is. */
public interface Notifier {
    void notify(User recipient, RideEvent event, String message);

    default boolean handles(RideEvent event) {
        return true;
    }
}
