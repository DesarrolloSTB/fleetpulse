package com.fleetpulse.coreapi.domain.trip;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Another road between the two places of a saved route. Without a name, it waits for the answer of the admin (FTW-335). */
public record RouteWay(UUID id, UUID routeId, @Nullable UUID tripRouteId, @Nullable String name, LineString geometry,
                       double distanceKm) {
}
