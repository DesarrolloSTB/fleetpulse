package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** What the screens show about the signal of a vehicle (FTW-195). Only core-api decides it. */
public enum VehicleStatus {
    ONLINE, PARKED, NO_SIGNAL;

    private static final Duration ONLINE_WINDOW = Duration.ofSeconds(30);
    /** Two reports of a parked tracker, which sends one every 5 minutes. */
    private static final Duration PARKED_WINDOW = Duration.ofMinutes(10);

    /** Parked goes first: if not, each report of a parked vehicle would show it online for 30 seconds. */
    public static VehicleStatus of(Instant lastData, @Nullable Boolean ignition, Instant now) {
        if (Boolean.FALSE.equals(ignition) && lastData.isAfter(now.minus(PARKED_WINDOW))) {
            return PARKED;
        }
        return lastData.isAfter(now.minus(ONLINE_WINDOW)) ? ONLINE : NO_SIGNAL;
    }
}
