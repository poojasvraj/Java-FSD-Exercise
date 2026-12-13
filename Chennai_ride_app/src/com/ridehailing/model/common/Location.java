package com.ridehailing.model.common;

import java.util.Locale;
import java.util.Objects;

/**
 * A named point on the map. Immutable. Two locations are equal when their coordinates match;
 * the name is only a label.
 */
public final class Location {
    private static final double EARTH_RADIUS_KM = 6371.0;

    private final String name;
    private final double latitude;
    private final double longitude;

    public Location(String name, double latitude, double longitude) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("A location needs a name");
        }
        if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) {
            throw new IllegalArgumentException("Invalid coordinates for " + name + ": " + latitude + ", " + longitude);
        }
        this.name = name;
        this.latitude = latitude;
        this.longitude = longitude;
    }

    public String getName() {
        return name;
    }

    public double getLatitude() {
        return latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    /** Straight-line distance in km using the haversine formula. */
    public double distanceTo(Location other) {
        Objects.requireNonNull(other, "other location");
        double dLat = Math.toRadians(other.latitude - latitude);
        double dLon = Math.toRadians(other.longitude - longitude);
        double a = Math.pow(Math.sin(dLat / 2), 2)
                + Math.cos(Math.toRadians(latitude)) * Math.cos(Math.toRadians(other.latitude))
                * Math.pow(Math.sin(dLon / 2), 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.sqrt(a));
    }

    public boolean isWithinKm(Location other, double km) {
        return distanceTo(other) <= km;
    }

    public boolean isWithinMeters(Location other, double meters) {
        return distanceTo(other) * 1000 <= meters;
    }

    /** A point part of the way to dest (0 = here, 1 = dest). Used for "end early" and "change destination". */
    public Location pointTowards(Location dest, double fraction, String pointName) {
        Objects.requireNonNull(dest, "destination");
        if (fraction < 0 || fraction > 1) {
            throw new IllegalArgumentException("Fraction must be between 0 and 1: " + fraction);
        }
        return new Location(pointName,
                latitude + (dest.latitude - latitude) * fraction,
                longitude + (dest.longitude - longitude) * fraction);
    }

    public static String km(double km) {
        return String.format(Locale.ROOT, "%.1f km", km);
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof Location other
                && Double.compare(latitude, other.latitude) == 0
                && Double.compare(longitude, other.longitude) == 0);
    }

    @Override
    public int hashCode() {
        return Objects.hash(latitude, longitude);
    }

    @Override
    public String toString() {
        return name;
    }
}
