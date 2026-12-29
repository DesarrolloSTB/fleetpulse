package com.fleetpulse.coreapi.domain.trip;

import java.time.OffsetDateTime;
import org.jspecify.annotations.Nullable;

/** What happened with one route of a trip. The "near" times are the start of the current stay at that place. */
public record RouteProgress(RouteStatus status, @Nullable OffsetDateTime nearOriginSince,
                            @Nullable OffsetDateTime startedAt, @Nullable OffsetDateTime nearDestinationSince,
                            @Nullable OffsetDateTime arrivedAt, @Nullable Place arrivedPosition, boolean arrivedFar) {
    public static final RouteProgress PLANNED =
            new RouteProgress(RouteStatus.PLANNED, null, null, null, null, null, false);

    RouteProgress nearOrigin(@Nullable OffsetDateTime since) {
        return new RouteProgress(status, since, startedAt, nearDestinationSince, arrivedAt, arrivedPosition, arrivedFar);
    }

    RouteProgress start(OffsetDateTime now) {
        return new RouteProgress(RouteStatus.ACTIVE, nearOriginSince, now, null, null, null, false);
    }

    RouteProgress nearDestination(@Nullable OffsetDateTime since) {
        return new RouteProgress(status, nearOriginSince, startedAt, since, arrivedAt, arrivedPosition, arrivedFar);
    }

    RouteProgress arrive(OffsetDateTime now, @Nullable Place position, boolean far) {
        return new RouteProgress(RouteStatus.ARRIVED, nearOriginSince, startedAt, nearDestinationSince, now, position, far);
    }

    /** The same times with other places: the vehicle is not near them until its next position. */
    RouteProgress elsewhere(boolean far) {
        return new RouteProgress(status, null, startedAt, null, arrivedAt, arrivedPosition, far);
    }

    RouteProgress cancel() {
        return new RouteProgress(RouteStatus.CANCELED, nearOriginSince, startedAt, nearDestinationSince, null, null, false);
    }
}
