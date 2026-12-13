package com.ridehailing.service;

import com.ridehailing.model.common.Location;
import com.ridehailing.model.user.Captain;
import com.ridehailing.model.user.User;
import com.ridehailing.model.vehicle.VehicleType;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Onboards captains and answers "who is free near here?". */
public class CaptainService {
    private final Map<String, Captain> captains = new LinkedHashMap<>();

    public Captain onboard(Captain captain) {
        captains.put(captain.getId(), captain);
        return captain;
    }

    public Captain find(String id) {
        Captain captain = captains.get(id);
        if (captain == null) {
            throw new IllegalArgumentException("No captain " + id);
        }
        return captain;
    }

    public Collection<Captain> all() {
        return Collections.unmodifiableCollection(captains.values());
    }

    /** Available captains of a type within km of a point, nearest first (ties by id). */
    public List<Captain> freeCaptainsNear(VehicleType type, Location point, double km, LocalDateTime now) {
        return captains.values().stream()
                .filter(c -> c.getStatus().canReceiveOffers() && c.isFreeBefore(now))
                .filter(c -> c.getVehicle().getType() == type && c.getLocation().isWithinKm(point, km))
                .sorted(nearestFirst(point))
                .toList();
    }

    public static Comparator<Captain> nearestFirst(Location point) {
        return Comparator.comparingDouble((Captain c) -> c.getLocation().distanceTo(point)).thenComparing(User::getId);
    }
}
