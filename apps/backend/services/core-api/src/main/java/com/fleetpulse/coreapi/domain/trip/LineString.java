package com.fleetpulse.coreapi.domain.trip;

import java.util.List;

/** GeoJSON LineString coordinates as pairs of [lon, lat]. */
public record LineString(List<List<Double>> coordinates) {

    public LineString {
        coordinates = coordinates.stream().map(List::copyOf).toList();
    }

    /** Two points are the straight line used when no routing service answered (ADR-013). */
    public boolean isRoad() {
        return coordinates.size() > 2;
    }
}
