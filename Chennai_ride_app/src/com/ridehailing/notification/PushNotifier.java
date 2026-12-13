package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

/** In-app push message: sent for every event. */
public class PushNotifier implements Notifier {
    private final NotificationLog log;
    private final SimulatedClock clock;

    public PushNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = log;
        this.clock = clock;
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        log.add(new NotificationLog.Entry(clock.now(), "PUSH", recipient, event, message));
    }
}
