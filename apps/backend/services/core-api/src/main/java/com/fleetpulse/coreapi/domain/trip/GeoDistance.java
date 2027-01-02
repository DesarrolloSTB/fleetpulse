package com.fleetpulse.coreapi.domain.trip;

import java.util.List;

/** Distances on the Earth's surface, used by routes, arrivals and the off route alert. */
public final class GeoDistance {
    private static final double EARTH_RADIUS_METRES = 6_371_000.0;

    private GeoDistance() {
    }

    /** Haversine distance in metres between two latitude/longitude points in degrees. */
    public static double metres(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * EARTH_RADIUS_METRES * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }

    /** Metres to the nearest of several roads. */
    public static double metresToNearest(double lat, double lon, List<LineString> roads) {
        return roads.stream().mapToDouble(road -> metresToLine(lat, lon, road)).min().orElse(Double.MAX_VALUE);
    }

    /** Metres from a point to the nearest place of a line. */
    public static double metresToLine(double lat, double lon, LineString line) {
        return placeOnLine(lat, lon, line).metresAway();
    }

    /** The nearest place of a line: how far it is, and how much of the line goes after it. */
    public record PlaceOnLine(double metresAway, double metresLeft, double metresTotal) {
    }

    /** Between two points of a road the Earth is flat enough. */
    public static PlaceOnLine placeOnLine(double lat, double lon, LineString line) {
        double nearest = Double.MAX_VALUE;
        double before = 0;
        double total = 0;
        double lonScale = Math.cos(Math.toRadians(lat));
        List<List<Double>> points = line.coordinates();
        for (int i = 1; i < points.size(); i++) {
            double fromLon = points.get(i - 1).get(0);
            double fromLat = points.get(i - 1).get(1);
            double toLon = points.get(i).get(0);
            double toLat = points.get(i).get(1);
            double dx = (toLon - fromLon) * lonScale;
            double dy = toLat - fromLat;
            double square = dx * dx + dy * dy;
            double along = square == 0 ? 0 : ((lon - fromLon) * lonScale * dx + (lat - fromLat) * dy) / square;
            double part = Math.clamp(along, 0, 1);
            double away = metres(lat, lon, fromLat + part * dy, fromLon + part * dx / lonScale);
            double length = metres(fromLat, fromLon, toLat, toLon);
            if (away < nearest) {
                nearest = away;
                before = total + part * length;
            }
            total += length;
        }
        return new PlaceOnLine(nearest, total - before, total);
    }
}
