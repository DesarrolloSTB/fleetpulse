package com.fleetpulse.coreapi.domain.sos;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An SOS alert and its associated {@code sos_event} metadata (FTW-186). Without a known position lat, lon and positionAt are null. */
public record SosAlert(
        UUID id,
        UUID accountId,
        UUID vehicleId,
        @Nullable UUID ownerId,
        Instant startedAt,
        Instant sentAt,
        Instant receivedAt,
        @Nullable Instant closedAt,
        @Nullable Double lat,
        @Nullable Double lon,
        @Nullable Instant positionAt,
        @Nullable String note,
        @Nullable UUID attendedBy) {
}
