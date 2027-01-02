package com.fleetpulse.coreapi.domain.zone;

import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** A circle on the map with a name (FTW-376). {@code placedAt} is when the circle was made or moved. */
public record Zone(UUID id, UUID accountId, String name, double lat, double lon, int radius,
                   @Nullable ZoneNotice notice, Instant placedAt) {
    /** A GPS moves some meters when it is still: at the edge it would enter and leave all the time. */
    private static final int MARGIN_METRES = 50;

    public enum Step { NOTHING, ALREADY_INSIDE, FIRST_INSIDE, ENTERED, ONLY_TOUCHED, LEFT }

    /** What a position of a vehicle means, with its open visit to this zone. */
    public Step next(@Nullable ZoneVisit visit, double atLat, double atLon, Instant at) {
        double metres = GeoDistance.metres(lat, lon, atLat, atLon);
        if (visit == null) {
            if (metres > radius) return Step.NOTHING;
            return at.isAfter(placedAt) ? Step.FIRST_INSIDE : Step.ALREADY_INSIDE;
        }
        if (!at.isAfter(visit.enteredAt())) return Step.NOTHING;
        if (visit.confirmed()) return metres > radius + MARGIN_METRES ? Step.LEFT : Step.NOTHING;
        return metres > radius ? Step.ONLY_TOUCHED : Step.ENTERED;
    }
}
