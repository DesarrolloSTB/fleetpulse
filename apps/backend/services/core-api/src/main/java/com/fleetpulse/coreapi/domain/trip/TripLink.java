package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import java.util.UUID;

/** The tracking link of a trip, for its customer. */
public record TripLink(UUID id, String token, OffsetDateTime expiresAt, boolean revoked) {
}
