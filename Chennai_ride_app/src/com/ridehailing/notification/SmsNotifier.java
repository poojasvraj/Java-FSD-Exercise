package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

/** SMS costs money, so it is sent only for important events. */
public class SmsNotifier implements Notifier {
    private final NotificationLog log;
    private final SimulatedClock clock;

    public SmsNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = log;
        this.clock = clock;
    }

    @Override
    public boolean handles(RideEvent event) {
        return event.isImportant();
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        log.add(new NotificationLog.Entry(clock.now(), "SMS", recipient, event, message));
    }
}
