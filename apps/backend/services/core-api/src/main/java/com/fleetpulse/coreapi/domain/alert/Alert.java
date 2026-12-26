package com.fleetpulse.coreapi.domain.alert;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The place is where the vehicle was when the alert started. It is null when nobody knew it (FTW-307). */
public record Alert(UUID id, UUID vehicleId, AlertType type, @Nullable String value, Instant startedAt,
                    @Nullable Instant closedAt, @Nullable Double lat, @Nullable Double lon,
                    @Nullable Instant positionAt) {
    public Alert(UUID id, UUID vehicleId, AlertType type, @Nullable String value, Instant startedAt,
                 @Nullable Instant closedAt) {
        this(id, vehicleId, type, value, startedAt, closedAt, null, null, null);
    }
}
