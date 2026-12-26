package com.fleetpulse.assistant.domain.mcp;

import java.time.Instant;
import java.util.UUID;

/** Read-only alert summary for a visible vehicle. */
public record AlertSnapshot(
        UUID id,
        UUID vehicleId,
        String plate,
        String type,
        String value,
        Instant startedAt,
        Instant closedAt) {
}
