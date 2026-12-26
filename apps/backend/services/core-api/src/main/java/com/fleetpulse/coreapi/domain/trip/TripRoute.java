package com.fleetpulse.coreapi.domain.trip;

import java.time.Duration;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One route of a trip: a copy of a saved route, with its customer, its progress and what really happened. */
public record TripRoute(UUID id, @Nullable UUID savedRouteId, boolean reversed, @Nullable UUID customerId,
                        @Nullable String customerName, Place origin, Place destination, RouteProgress progress,
                        RouteFacts facts) {
    /** The copy of a saved route for a new trip. Reversed, it goes from B to A. */
    public static TripRoute plan(SavedRoute route, @Nullable Customer customer, boolean reversed) {
        return new TripRoute(UUID.randomUUID(), route.id(), reversed,
                customer == null ? null : customer.id(), customer == null ? null : customer.name(),
                reversed ? route.destination() : route.origin(), reversed ? route.origin() : route.destination(),
                RouteProgress.PLANNED, RouteFacts.NONE);
    }

    public TripRoute addedBy(String driver) {
        return new TripRoute(id, savedRouteId, reversed, customerId, customerName, origin, destination, progress,
                new RouteFacts(facts.driverName(), facts.distanceKm(), facts.movingMinutes(), driver));
    }

    public RouteStatus status() {
        return progress.status();
    }

    /** The time of the route that was not moving. */
    public @Nullable Double stoppedMinutes() {
        if (facts.movingMinutes() == null) return null;
        double total = Duration.between(progress.startedAt(), progress.arrivedAt()).toSeconds() / 60.0;
        return Math.max(0, total - facts.movingMinutes());
    }

    TripRoute with(RouteProgress changed) {
        return new TripRoute(id, savedRouteId, reversed, customerId, customerName, origin, destination, changed, facts);
    }
}
