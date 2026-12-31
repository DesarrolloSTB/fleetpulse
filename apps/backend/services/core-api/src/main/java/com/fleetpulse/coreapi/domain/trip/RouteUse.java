package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;

import org.jspecify.annotations.Nullable;

/** A route, how many trips have it and when the last of them started (FTW-360). */
public record RouteUse(SavedRoute route, int trips, @Nullable OffsetDateTime lastUsedAt) {
}
