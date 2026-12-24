package com.fleetpulse.coreapi.domain.trip;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** What the admin chooses for one route of a trip. */
public record PlannedRoute(UUID savedRouteId, @Nullable UUID customerId, boolean reverse) {
}
