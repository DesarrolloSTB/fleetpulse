package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import java.util.UUID;

/** The tracking link of one customer of a trip. */
public record TripLink(UUID id, String token, OffsetDateTime expiresAt, boolean revoked, UUID customerId,
                       String customerName, boolean customerHasEmail) {
}
