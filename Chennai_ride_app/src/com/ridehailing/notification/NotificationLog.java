package com.ridehailing.notification;

import com.ridehailing.model.user.User;
import com.ridehailing.time.SimulatedClock;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Every message sent on every channel, so it can be printed per user. */
public class NotificationLog {

    public record Entry(LocalDateTime at, String channel, User recipient, RideEvent event, String message) {
        @Override
        public String toString() {
            return String.format("%s [%-8s] %-17s %s", SimulatedClock.format(at), channel, event, message);
        }
    }

    private final List<Entry> entries = new ArrayList<>();

    public void add(Entry entry) {
        entries.add(entry);
    }

    public List<Entry> forUser(User user) {
        return entries.stream().filter(e -> e.recipient().equals(user)).toList();
    }

    public String textFor(User user) {
        return forUser(user).stream().map(e -> "    " + e).collect(Collectors.joining(System.lineSeparator()));
    }

    public int size() {
        return entries.size();
    }
}
