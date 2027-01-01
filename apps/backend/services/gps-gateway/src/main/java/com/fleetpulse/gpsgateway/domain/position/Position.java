package com.fleetpulse.gpsgateway.domain.position;

import com.fleetpulse.gpsgateway.domain.device.Signal;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A validated tracker position, with speed expressed in kilometres per hour. The ignition tells if
 * the engine is on; it is null when the device does not report it (a phone). A tracker tells how many
 * satellites it uses, and a phone the possible error of the position in metres.
 */
public record Position(
        String imei,
        double lat,
        double lon,
        Instant recordedAt,
        Double speedKmh,
        Double bearing,
        Boolean ignition,
        @Nullable Integer satellites,
        @Nullable Double accuracy) {

    private static final double KNOTS_TO_KMH = 1.852;
    private static final int EARTH_RADIUS_METRES = 6_371_000;
    private static final Duration MAX_FUTURE_SKEW = Duration.ofMinutes(5);
    /** 1e11 seconds is the year 5138: anything above is a timestamp in milliseconds. */
    private static final long MAX_UNIX_SECONDS = 100_000_000_000L;

    /** A device that does not tell how good its position is. */
    public Position(String imei, double lat, double lon, Instant recordedAt, Double speedKmh, Double bearing,
                    Boolean ignition) {
        this(imei, lat, lon, recordedAt, speedKmh, bearing, ignition, null, null);
    }

    public Position {
        if (imei == null || imei.trim().isBlank()) {
            throw new InvalidPositionException("IMEI must not be blank");
        }
        imei = imei.trim();
        // PostgreSQL rejects a null character in a text (FTW-364).
        if (imei.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidPositionException("IMEI contains invalid characters");
        }
        Objects.requireNonNull(recordedAt, "recordedAt must not be null");
        if (!Double.isFinite(lat) || lat < -90 || lat > 90) {
            throw new InvalidPositionException("Latitude must be between -90 and 90");
        }
        if (!Double.isFinite(lon) || lon < -180 || lon > 180) {
            throw new InvalidPositionException("Longitude must be between -180 and 180");
        }
        if (speedKmh != null && !Double.isFinite(speedKmh)) {
            throw new InvalidPositionException("Speed must be finite");
        }
        if (bearing != null && (!Double.isFinite(bearing) || bearing < 0 || bearing > 360)) {
            throw new InvalidPositionException("Bearing must be between 0 and 360");
        }
    }

    /** Creates a position from the units and unix timestamp used by the OsmAnd protocol. */
    public static Position fromOsmand(
            String imei,
            double lat,
            double lon,
            long unixTimestamp,
            Double speedKnots,
            Double bearing,
            Instant now) {
        Objects.requireNonNull(now, "now must not be null");

        // Seconds only (contract): a value in milliseconds or a 0 sent without a GPS fix is rejected
        // with a clear message instead of a date in the year 57000 or in 1970.
        if (unixTimestamp <= 0 || unixTimestamp > MAX_UNIX_SECONDS) {
            throw new InvalidPositionException("timestamp must be Unix time in seconds");
        }
        Instant recordedAt = Instant.ofEpochSecond(unixTimestamp);
        Double speedKmh = speedKnots == null ? null : speedKnots * KNOTS_TO_KMH;
        return new Position(imei, lat, lon, recordedAt, speedKmh, bearing, null).notAfter(now);
    }

    public @Nullable Signal gpsSignal() {
        if (satellites != null) {
            return Signal.ofSatellites(satellites);
        }
        return accuracy == null ? null : Signal.ofAccuracy(accuracy);
    }

    public Position withSpeed(@Nullable Double kmh) {
        return new Position(imei, lat, lon, recordedAt, kmh, bearing, ignition, satellites, accuracy);
    }

    /** Distance in a straight line, with the haversine formula. */
    public double metresTo(double otherLat, double otherLon) {
        return metresBetween(lat, lon, otherLat, otherLon);
    }

    public static double metresBetween(double lat, double lon, double otherLat, double otherLon) {
        double halfLat = Math.toRadians(otherLat - lat) / 2;
        double halfLon = Math.toRadians(otherLon - lon) / 2;
        double a = Math.pow(Math.sin(halfLat), 2)
                + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(otherLat)) * Math.pow(Math.sin(halfLon), 2);
        return 2 * EARTH_RADIUS_METRES * Math.asin(Math.sqrt(a));
    }

    /** Rejects a date in the future; it allows a small difference between the clocks. */
    public Position notAfter(Instant now) {
        if (recordedAt.isAfter(now.plus(MAX_FUTURE_SKEW))) {
            throw new InvalidPositionException("Timestamp must not be more than 5 minutes in the future");
        }
        return this;
    }
}
