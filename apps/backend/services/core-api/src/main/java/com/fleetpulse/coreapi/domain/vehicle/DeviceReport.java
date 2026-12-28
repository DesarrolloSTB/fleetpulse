package com.fleetpulse.coreapi.domain.vehicle;

import java.time.Duration;
import java.time.Instant;

/** Last sign of a device, and whether it is still on. */
public record DeviceReport(Instant lastAt, boolean on) {

    static DeviceReport of(Instant lastAt, Duration silence, Instant now) {
        return new DeviceReport(lastAt, lastAt.isAfter(now.minus(silence)));
    }
}
