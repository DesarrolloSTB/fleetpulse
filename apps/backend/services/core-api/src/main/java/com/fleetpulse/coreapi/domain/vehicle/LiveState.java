package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Last known state of a vehicle. The ignition (engine on) is null when the device does not report it.
 * {@code signalAt} is the newer of the last position and the last engine packet. */
public record LiveState(
        double lat,
        double lon,
        @Nullable Double speed,
        @Nullable Double heading,
        @Nullable Boolean ignition,
        Instant recordedAt,
        boolean online,
        VehicleStatus status,
        @Nullable Instant stoppedAt,
        Instant signalAt) {
}
