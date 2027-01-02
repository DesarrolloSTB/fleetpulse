package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The planned road of a trip of now, and how long it takes in the plan (FTW-377). */
public record RouteAhead(UUID id, UUID accountId, UUID vehicleId, OffsetDateTime startedAt, LineString road,
                         @Nullable Double plannedMinutes) {
    private static final double OFF_ROUTE_METRES = 500;
    /** Without a plan, the speed of fewer kilometers can be the one of a city. */
    private static final double ENOUGH_KM = 20;

    /**
     * Minutes to the end of the road, or nothing when they are not known. At the start it is the speed of the plan. The more
     * the vehicle drove, the more its real speed counts.
     */
    public Optional<Double> minutesLeft(Place position, double drivenKm, double movingMinutes) {
        var place = GeoDistance.placeOnLine(position.lat(), position.lon(), road);
        if (!road.isRoad() || place.metresAway() > OFF_ROUTE_METRES) return Optional.empty();
        double left = place.metresLeft() / 1000;
        if (left == 0) return Optional.of(0.0);
        if (plannedMinutes == null) {
            return drivenKm < ENOUGH_KM ? Optional.empty() : Optional.of(left * movingMinutes / drivenKm);
        }
        double planned = left * plannedMinutes * 1000 / place.metresTotal();
        return Optional.of(left * (movingMinutes + planned) / (drivenKm + left));
    }
}
