package com.fleetpulse.coreapi.domain.trip;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What the admin chooses for one route of a trip: one that already waits in it, or a saved route. */
public record PlannedRoute(@Nullable UUID tripRouteId, @Nullable UUID savedRouteId, @Nullable UUID customerId, boolean reverse) {
}
