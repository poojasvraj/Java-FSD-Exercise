package com.ridehailing.model.ride;

import com.ridehailing.time.SimulatedClock;

import java.time.LocalDateTime;
import java.util.Objects;

/** One line of a ride's history: when, the status at that moment, and what happened. */
public record TimelineEntry(LocalDateTime at, RideStatus status, String note) {
    public TimelineEntry {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(status, "status");
        Objects.requireNonNull(note, "note");
    }

    @Override
    public String toString() {
        return String.format("%s  %-24s %s", SimulatedClock.format(at), status.getLabel(), note);
    }
}
