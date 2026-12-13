package com.ridehailing.service;

import com.ridehailing.exception.InvalidRideStatusException;
import com.ridehailing.model.ride.Ride;
import com.ridehailing.model.user.Captain;

import java.util.Comparator;
import java.util.List;

/** Ratings for completed rides (once per side), the leaderboard and flagged captains. */
public class RatingService {

    /** Highest average first, then more ratings first, then by id so the order is always the same. */
    private static final class LeaderboardOrder implements Comparator<Captain> {
        @Override
        public int compare(Captain a, Captain b) {
            int byAverage = Double.compare(b.getAverageRating(), a.getAverageRating());
            if (byAverage != 0) {
                return byAverage;
            }
            int byCount = Integer.compare(b.getRatingCount(), a.getRatingCount());
            return byCount != 0 ? byCount : a.getId().compareTo(b.getId());
        }
    }

    private final CaptainService captainService;

    public RatingService(CaptainService captainService) {
        this.captainService = captainService;
    }

    public void rateCaptain(Ride ride, int stars) throws InvalidRideStatusException {
        requireStars(stars);
        ride.markCaptainRated();
        ride.getCaptain().receiveRating(stars);
    }

    public void rateCustomer(Ride ride, int stars) throws InvalidRideStatusException {
        requireStars(stars);
        ride.markCustomerRated();
        ride.getCustomer().receiveRating(stars);
    }

    private static void requireStars(int stars) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("A rating is 1 to 5 stars, not " + stars);
        }
    }

    public List<Captain> leaderboard() {
        return captainService.all().stream()
                .filter(c -> c.getRatingCount() > 0)
                .sorted(new LeaderboardOrder())
                .toList();
    }

    /** Average below 4.0 after at least 5 ratings. */
    public List<Captain> flaggedCaptains() {
        return captainService.all().stream().filter(Captain::isFlagged).sorted(new LeaderboardOrder()).toList();
    }
}
