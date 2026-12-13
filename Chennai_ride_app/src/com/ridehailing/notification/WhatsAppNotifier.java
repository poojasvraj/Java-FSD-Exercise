package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

import java.util.EnumSet;
import java.util.Set;

/**
 * Bonus: a new channel added without touching a single line of RideService (open/closed principle).
 * It is simply one more Notifier in the list ChennaiWorld hands to RideService.
 */
public class WhatsAppNotifier implements Notifier {
    private static final Set<RideEvent> EVENTS = EnumSet.of(RideEvent.CAPTAIN_ASSIGNED, RideEvent.RIDE_COMPLETED);

    private final NotificationLog log;
    private final SimulatedClock clock;

    public WhatsAppNotifier(NotificationLog log, SimulatedClock clock) {
        this.log = log;
        this.clock = clock;
    }

    @Override
    public boolean handles(RideEvent event) {
        return EVENTS.contains(event);
    }

    @Override
    public void notify(User recipient, RideEvent event, String message) {
        log.add(new NotificationLog.Entry(clock.now(), "WHATSAPP", recipient, event, message));
    }
}
