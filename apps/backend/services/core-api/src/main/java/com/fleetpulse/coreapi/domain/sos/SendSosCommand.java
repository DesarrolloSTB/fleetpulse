package com.fleetpulse.coreapi.domain.sos;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Input for raising an SOS from a vehicle (FTW-186). */
public record SendSosCommand(
        @Nullable UUID clientId,
        @Nullable Double lat,
        @Nullable Double lon,
        @Nullable Instant sentAt) {
}
