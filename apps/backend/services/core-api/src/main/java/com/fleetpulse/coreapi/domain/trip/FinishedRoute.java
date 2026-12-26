package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import java.util.UUID;

/** A route that arrived and has no totals yet. */
public record FinishedRoute(UUID id, UUID accountId, UUID vehicleId, OffsetDateTime startedAt, OffsetDateTime arrivedAt) {
}
