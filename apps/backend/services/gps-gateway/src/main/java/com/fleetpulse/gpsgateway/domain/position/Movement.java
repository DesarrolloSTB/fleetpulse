package com.fleetpulse.gpsgateway.domain.position;

import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * Whether a vehicle moves, and since when (FTW-314). It needs only positions, because a phone knows
 * nothing about the engine. The place is the last position that was a real step, {@code at} is its time
 * and {@code seen} is the time of the last position.
 */
public record Movement(double lat, double lon, Instant at, Instant seen, boolean moving, Instant since) {
    /** A still GPS gives a slightly different position each time: the same limit as the statistics (FTW-276). */
    private static final double DRIFT_METRES = 20;
    /** For a device that says that it is still, or a parked vehicle (FTW-313), only a long step is another place. */
    private static final double FAR_METRES = 100;
    private static final double STILL_KMH = 1;
    private static final double MAX_KMH = 150;
    private static final Duration STOP = Duration.ofMinutes(1);
    /** Nobody knows what the vehicle did in a longer time without positions: the same limit as the trips (FTW-308). */
    private static final Duration SILENCE = Duration.ofMinutes(5);

    public static Movement first(Position position) {
        Instant now = position.recordedAt();
        boolean moving = position.speedKmh() != null && !saysStill(position);
        return new Movement(position.lat(), position.lon(), now, now, moving, now);
    }

    /** Null for a late position and for a jump: no vehicle is that fast. */
    public @Nullable Double speedTo(Position position) {
        if (!position.recordedAt().isAfter(seen)) {
            return null;
        }
        double metres = position.metresTo(lat, lon);
        if (metres < drift(position)) {
            return 0.0;
        }
        // The small steps of a slow vehicle add up. The time of a stop does not count.
        double seconds = Duration.between(moving ? at : seen, position.recordedAt()).toMillis() / 1000.0;
        double kmh = metres / seconds * 3.6;
        return kmh > MAX_KMH ? null : kmh;
    }

    public Movement next(Position position) {
        if (speedTo(position) == null) {
            return this;
        }
        Instant now = position.recordedAt();
        if (position.metresTo(lat, lon) < drift(position)) {
            boolean stops = moving && Duration.between(at, now).compareTo(STOP) >= 0;
            return new Movement(lat, lon, at, now, moving && !stops, stops ? at : since);
        }
        boolean silent = Duration.between(seen, now).compareTo(SILENCE) > 0;
        boolean moves = moving && !silent || !saysStill(position);
        Instant from = silent ? now : moving ? since : moves ? seen : now;
        return new Movement(position.lat(), position.lon(), now, now, moves, from);
    }

    /** The error of the position makes the drift longer. */
    private static double drift(Position position) {
        if (saysStill(position) || Boolean.FALSE.equals(position.ignition())) {
            return FAR_METRES;
        }
        return DRIFT_METRES + (position.accuracy() == null ? 0 : position.accuracy());
    }

    private static boolean saysStill(Position position) {
        return position.speedKmh() != null && position.speedKmh() < STILL_KMH;
    }
}
