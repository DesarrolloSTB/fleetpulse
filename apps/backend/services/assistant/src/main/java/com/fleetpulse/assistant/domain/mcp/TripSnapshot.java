package com.fleetpulse.assistant.domain.mcp;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Read-only trip summary for a visible vehicle. */
public record TripSnapshot(
        UUID id,
        UUID vehicleId,
        String plate,
        String status,
        Instant createdAt,
        Instant startedAt,
        Instant arrivedAt,
        Instant endedAt,
        List<TripRouteSummary> routes) {

    public TripSnapshot {
        routes = routes == null ? List.of() : List.copyOf(routes);
    }
}
