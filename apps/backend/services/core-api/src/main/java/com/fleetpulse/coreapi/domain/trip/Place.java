package com.fleetpulse.coreapi.domain.trip;

import org.jspecify.annotations.Nullable;

/** A point of a route with an optional display name. */
public record Place(@Nullable String name, double lat, double lon) {
}
