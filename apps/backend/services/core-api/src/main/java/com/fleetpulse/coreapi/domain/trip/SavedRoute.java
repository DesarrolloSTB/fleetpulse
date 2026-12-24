package com.fleetpulse.coreapi.domain.trip;

import java.util.UUID;

/** Stored route with its calculated geometry; distance and duration are not stored. */
public record SavedRoute(
        UUID id,
        UUID accountId,
        String name,
        Place origin,
        Place destination,
        LineString geometry,
        CalculationType calculationType) {
}
