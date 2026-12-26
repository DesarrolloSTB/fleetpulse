package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A route that arrived and has no totals yet. {@code routeId} is its saved route, or nothing when the road cannot teach
 * another way: the route was only for one trip, or the vehicle arrived far (FTW-335).
 */
public record FinishedRoute(UUID id, UUID accountId, UUID vehicleId, OffsetDateTime startedAt, OffsetDateTime arrivedAt,
                            @Nullable UUID routeId, boolean reversed) {
}
