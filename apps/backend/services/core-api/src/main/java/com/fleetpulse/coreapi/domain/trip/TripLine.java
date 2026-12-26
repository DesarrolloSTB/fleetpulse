package com.fleetpulse.coreapi.domain.trip;

import java.util.UUID;

/** The planned line of one route of a trip, with fewer points: it is for a map of the country. */
public record TripLine(UUID tripRouteId, LineString geometry) {
}
