package com.fleetpulse.coreapi.domain.tracking;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Who drives the vehicle and what it does now, for the person of a private link (FTW-346). Without {@code tripStartedAt} it
 * has no trip now. The names of the places and of the customers stay out: a place is told by its position.
 */
public record PrivateTrack(@Nullable String driverName, @Nullable String driverPhone, @Nullable Instant tripStartedAt,
                           boolean hasNextTrip, @Nullable Instant sosAt) {
}
