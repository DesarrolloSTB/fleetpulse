package com.fleetpulse.coreapi.domain.tracking;

import java.time.Instant;
import java.util.UUID;

/** A vehicle share link persisted in {@code share_link} (FTW-179). */
public record VehicleShareLink(
        UUID id,
        String token,
        String kind,
        UUID vehicleId,
        Instant expiresAt,
        boolean revoked) {
}
