package com.fleetpulse.assistant.domain.mcp;

import java.time.Instant;

/** Read-only summary of one route stop inside a trip. */
public record TripRouteSummary(
        String customerName,
        String status,
        Instant arrivedAt,
        boolean arrivedFar) {
}
