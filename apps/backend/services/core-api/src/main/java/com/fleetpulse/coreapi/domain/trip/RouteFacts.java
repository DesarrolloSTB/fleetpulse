package com.fleetpulse.coreapi.domain.trip;

import org.jspecify.annotations.Nullable;

/** What a manager asks about a route: who drove it, and its real kilometers and minutes moving (FTW-308). */
public record RouteFacts(@Nullable String driverName, @Nullable Double distanceKm, @Nullable Double movingMinutes) {
    public static final RouteFacts NONE = new RouteFacts(null, null, null);
}
