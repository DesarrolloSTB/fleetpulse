package com.fleetpulse.gpsgateway.domain.sos;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** An SOS of a linked phone. {@code clientId} is the same in each retry; the position can be unknown. */
public record PhoneSos(UUID clientId, Instant sentAt, @Nullable Position position) {
    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(5);

    /** A phone with a wrong clock can still ask for help: a time in the future becomes {@code now}. */
    public PhoneSos notAfter(Instant now) {
        return sentAt.isAfter(now.plus(MAX_FUTURE_SKEW)) ? new PhoneSos(clientId, now, position) : this;
    }
}
