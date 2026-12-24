package com.fleetpulse.coreapi.domain.trip;

import java.util.List;

/** GeoJSON LineString coordinates as pairs of [lon, lat]. */
public record LineString(List<List<Double>> coordinates) {

    public LineString {
        coordinates = coordinates.stream().map(List::copyOf).toList();
    }
}
