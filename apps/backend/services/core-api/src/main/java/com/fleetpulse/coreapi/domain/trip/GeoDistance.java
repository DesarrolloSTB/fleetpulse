package com.fleetpulse.coreapi.domain.trip;

/** Distance on the Earth's surface, used by straight-line routes and pending arrival checks. */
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
}
