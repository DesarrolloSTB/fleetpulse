package com.fleetpulse.gpsgateway.domain.device;

import java.time.Duration;
import java.time.Instant;

/** Days of position history of each plan (Confluence 1.4). Same codes as {@code account.plan}. */
public enum Plan {
    PERSONAL(7),
    FLEET(30),
    BUSINESS(90);

    private final Duration history;

    Plan(int historyDays) {
        this.history = Duration.ofDays(historyDays);
    }

    public Instant expiryOf(Instant recordedAt) {
        return recordedAt.plus(history);
    }
}
