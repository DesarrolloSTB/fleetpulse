package com.fleetpulse.coreapi.domain.tracking;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * A private link of a vehicle, for the users who can share it (FTW-179). With {@code arrivalPlace} it ends on the arrival
 * there, and an empty one is a place without a name (FTW-346).
 */
public record VehicleShareLink(
        UUID id,
        String token,
        String kind,
        UUID vehicleId,
        Instant expiresAt,
        boolean revoked,
        @Nullable String arrivalPlace,
        @Nullable UUID createdBy,
        @Nullable String createdByName) {
}
