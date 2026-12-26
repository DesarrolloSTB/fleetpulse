package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Last known state of a vehicle. The ignition (engine on) is null when the device does not report it.
 * {@code signalAt} is the newer of the last position and the last engine packet. The battery is a percent;
 * {@code powered} is false when the GPS gets no power from the vehicle, and null for a phone. A signal is
 * null when the device does not report it: a phone tells nothing about its mobile signal. The movement is
 * null when the vehicle does not report now. */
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
        Instant signalAt,
        @Nullable Integer battery,
        @Nullable Boolean powered,
        @Nullable Signal gpsSignal,
        @Nullable Signal mobileSignal,
        @Nullable Movement movement) {
}
