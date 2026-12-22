package com.fleetpulse.coreapi.domain.alert;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record Alert(UUID id, UUID vehicleId, AlertType type, @Nullable String value, Instant startedAt,
                    @Nullable Instant closedAt) {
}
