package com.ridehailing.model.common;

import com.ridehailing.exception.OutOfServiceAreaException;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;

/** The city the app serves (Chennai Metro), its hotspots, congested zones and peak hours. */
public final class ServiceArea {
    public static final String NAME = "Chennai Metro";
    public static final double MIN_LATITUDE = 12.80;
    public static final double MAX_LATITUDE = 13.20;
    public static final double MIN_LONGITUDE = 80.00;
    public static final double MAX_LONGITUDE = 80.32;
    public static final double HOTSPOT_RADIUS_KM = 1.5;
    public static final double CONGESTED_RADIUS_KM = 3.0;

    private static final List<Location> HOTSPOTS = List.of(
            ChennaiPlaces.CHENNAI_CENTRAL, ChennaiPlaces.KOYAMBEDU, ChennaiPlaces.CHENNAI_AIRPORT);
    private static final List<Location> CONGESTED_ZONES = List.of(
            ChennaiPlaces.T_NAGAR, ChennaiPlaces.KOYAMBEDU, ChennaiPlaces.PERUNGUDI, ChennaiPlaces.SHOLINGANALLUR);

    private ServiceArea() {
    }

    public static boolean contains(Location location) {
        double lat = location.getLatitude();
        double lon = location.getLongitude();
        return lat >= MIN_LATITUDE && lat <= MAX_LATITUDE && lon >= MIN_LONGITUDE && lon <= MAX_LONGITUDE;
    }

    public static void requireInside(Location location, String what) throws OutOfServiceAreaException {
        if (!contains(location)) {
            throw new OutOfServiceAreaException(what + " " + location + " is outside " + NAME);
        }
    }

    public static boolean isHotspot(Location location) {
        return HOTSPOTS.stream().anyMatch(spot -> spot.isWithinKm(location, HOTSPOT_RADIUS_KM));
    }

    public static boolean isCongested(Location location) {
        return CONGESTED_ZONES.stream().anyMatch(zone -> zone.isWithinKm(location, CONGESTED_RADIUS_KM));
    }

    /** 8:00-11:00 AM and 5:00-9:00 PM. */
    public static boolean isPeakHour(LocalDateTime time) {
        LocalTime t = time.toLocalTime();
        return between(t, 8, 11) || between(t, 17, 21);
    }

    private static boolean between(LocalTime t, int fromHour, int toHour) {
        return !t.isBefore(LocalTime.of(fromHour, 0)) && t.isBefore(LocalTime.of(toHour, 0));
    }
}
