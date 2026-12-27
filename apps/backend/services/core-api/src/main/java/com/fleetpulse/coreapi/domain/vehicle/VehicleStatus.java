package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** What the screens show about the signal of a vehicle (FTW-195). Only core-api decides it. */
public enum VehicleStatus {
    ONLINE, PARKED, NO_SIGNAL, TRACKING_STOPPED;

    private static final Duration ONLINE_WINDOW = Duration.ofSeconds(30);
    /** A phone that does not move sends one position per minute, to save its battery (FTW-296). */
    private static final Duration STILL_WINDOW = Duration.ofSeconds(90);
    /** The same limit as LocationPace of the phone: 1.5 m/s. */
    private static final double STILL_KMH = 5.4;
    /** A parked tracker rests up to 31 minutes (FTW-352). */
    private static final Duration PARKED_WINDOW = Duration.ofMinutes(40);
    private static final Duration TOWED_WINDOW = Duration.ofMinutes(10);

    public static VehicleStatus of(Instant recordedAt, Instant engineAt, @Nullable Instant stoppedAt,
            @Nullable Boolean ignition, @Nullable Double speedKmh, boolean moving, Instant now) {
        if (stoppedAt != null && stoppedAt.isAfter(recordedAt)) {
            return TRACKING_STOPPED;
        }
        Instant lastData = engineAt.isAfter(recordedAt) ? engineAt : recordedAt;
        if (Boolean.FALSE.equals(ignition) && lastData.isAfter(now.minus(PARKED_WINDOW))) {
            // With the engine off, a vehicle that moves is on a tow truck (FTW-313).
            return moving && recordedAt.isAfter(now.minus(TOWED_WINDOW)) ? ONLINE : PARKED;
        }
        return isRecent(lastData, speedKmh, now) ? ONLINE : NO_SIGNAL;
    }

    public static boolean isRecent(Instant data, @Nullable Double speedKmh, Instant now) {
        boolean moving = speedKmh != null && speedKmh > STILL_KMH;
        return data.isAfter(now.minus(moving ? ONLINE_WINDOW : STILL_WINDOW));
    }
}
