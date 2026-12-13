package com.ridehailing.time;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;

/**
 * The only source of "now" in the app. It starts at a fixed time and moves only when told to,
 * so every run prints exactly the same output (the system clock is never read).
 */
public final class SimulatedClock {
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private LocalDateTime now;

    public SimulatedClock(LocalDateTime start) {
        this.now = Objects.requireNonNull(start, "start");
    }

    public LocalDateTime now() {
        return now;
    }

    public void advanceMinutes(long minutes) {
        if (minutes < 0) {
            throw new IllegalArgumentException("The clock cannot go back");
        }
        now = now.plusMinutes(minutes);
    }

    public void advanceTo(LocalDateTime time) {
        if (time.isBefore(now)) {
            throw new IllegalArgumentException("The clock cannot go back from " + this + " to " + format(time));
        }
        now = time;
    }

    public static String format(LocalDateTime time) {
        return time.format(HH_MM);
    }

    @Override
    public String toString() {
        return format(now);
    }
}
