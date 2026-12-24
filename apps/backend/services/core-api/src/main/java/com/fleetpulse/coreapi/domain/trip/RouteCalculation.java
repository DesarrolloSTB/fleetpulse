package com.fleetpulse.coreapi.domain.trip;

/** Geometry, distance and duration of a route, plus the method that really produced it. */
public record RouteCalculation(
        LineString geometry,
        double distanceKm,
        double durationMin,
        CalculationType calculationType) {
}
