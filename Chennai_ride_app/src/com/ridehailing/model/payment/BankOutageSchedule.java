package com.ridehailing.model.payment;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** Announced bank downtime windows. UPI payments to a bank fail while it is down. */
public class BankOutageSchedule {
    private record Window(String bankHandle, LocalDateTime from, LocalDateTime to) {
    }

    private final List<Window> windows = new ArrayList<>();

    public void add(String bankHandle, LocalDateTime from, LocalDateTime to) {
        Objects.requireNonNull(bankHandle, "bankHandle");
        if (!to.isAfter(from)) {
            throw new IllegalArgumentException("An outage must end after it starts");
        }
        windows.add(new Window(bankHandle.toLowerCase(Locale.ROOT), from, to));
    }

    public boolean isDown(String bankHandle, LocalDateTime at) {
        String bank = bankHandle.toLowerCase(Locale.ROOT);
        return windows.stream().anyMatch(w -> w.bankHandle().equals(bank) && !at.isBefore(w.from()) && at.isBefore(w.to()));
    }
}
