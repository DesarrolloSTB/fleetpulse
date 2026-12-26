package com.fleetpulse.gpsgateway.adapters.out.redis;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Message of the position channels (Confluence 4.7). The web reads it as it is. */
@JsonInclude(JsonInclude.Include.NON_NULL)
record PositionMessage(
        String type,
        UUID vehicleId,
        Instant time,
        double lat,
        double lng,
        @Nullable Double speed,
        @Nullable Boolean ignition,
        @Nullable Integer battery,
        @Nullable Boolean powered,
        @Nullable String gpsSignal,
        @Nullable String mobileSignal,
        @Nullable Movement movement,
        boolean online) {

    record Movement(boolean moving, Instant since) {
    }
}
