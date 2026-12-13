package com.ridehailing.model.user;

import com.ridehailing.model.common.Location;

import java.util.Objects;
import java.util.regex.Pattern;

/** Anyone using the app. Two users are the same person when their ids match. */
public abstract class User {
    private static final Pattern PHONE = Pattern.compile("\\+91 \\d{5} \\d{5}");

    private final String id;
    private final String name;
    private final String phone;
    private Location location;
    private int ratingCount;
    private int ratingTotal;

    protected User(String id, String name, String phone, Location location) {
        this(id, name, phone, location, 0, 0);
    }

    /** For people who join with a rating history (an existing captain moving to the platform). */
    protected User(String id, String name, String phone, Location location, int ratingCount, int ratingTotal) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Name cannot be blank");
        }
        if (phone == null || !PHONE.matcher(phone).matches()) {
            throw new IllegalArgumentException("Phone must look like +91 98401 23456: " + phone);
        }
        if (ratingCount < 0 || ratingTotal < ratingCount || ratingTotal > ratingCount * 5) {
            throw new IllegalArgumentException("Impossible rating history: " + ratingCount + " ratings, " + ratingTotal + " stars");
        }
        this.id = Objects.requireNonNull(id, "id");
        this.name = name;
        this.phone = phone;
        this.location = Objects.requireNonNull(location, "location");
        this.ratingCount = ratingCount;
        this.ratingTotal = ratingTotal;
    }

    public abstract String getRole();

    /** Only subclasses decide when a user moves (GPS update, reaching a pickup, a drop). */
    protected final void moveTo(Location newLocation) {
        this.location = Objects.requireNonNull(newLocation, "location");
    }

    public final void receiveRating(int stars) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("A rating is 1 to 5 stars, not " + stars);
        }
        ratingCount++;
        ratingTotal += stars;
    }

    public final double getAverageRating() {
        return ratingCount == 0 ? 0.0 : (double) ratingTotal / ratingCount;
    }

    public final int getRatingCount() {
        return ratingCount;
    }

    public String getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getPhone() {
        return phone;
    }

    public Location getLocation() {
        return location;
    }

    @Override
    public final boolean equals(Object o) {
        return this == o || (o instanceof User other && id.equals(other.id));
    }

    @Override
    public final int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return name + " (" + id + ")";
    }
}
