package com.fleetpulse.coreapi.domain.trip;

import org.jspecify.annotations.Nullable;

/**
 * What a manager asks about a route: who drove it, and its real kilometers and minutes moving (FTW-308).
 * {@code addedBy} is the driver who added it, or nothing when the admin did it (FTW-334).
 */
public record RouteFacts(@Nullable String driverName, @Nullable Double distanceKm, @Nullable Double movingMinutes,
                         @Nullable String addedBy) {
    public static final RouteFacts NONE = new RouteFacts(null, null, null, null);
}
