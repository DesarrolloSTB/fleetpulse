package com.fleetpulse.gpsgateway.domain.backup;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * What the server remembers of the GPS of a vehicle, to know when the phone takes its place (FTW-289).
 * {@code phoneNear} is null until both could be compared. The phone covers from {@code coverFrom} to {@code coverUntil}.
 */
public record GpsTrace(
        Instant seenAt,
        @Nullable Fix fix,
        @Nullable Boolean ignition,
        @Nullable Boolean phoneNear,
        @Nullable Instant coverFrom,
        @Nullable Instant coverUntil) {

    /** A GPS that never reported: the phone covers from its first point. */
    public static final GpsTrace NOTHING = new GpsTrace(Instant.EPOCH, null, null, null, null, null);

    /** The GPS reports every 10 seconds with the engine on, and every 5 minutes with the engine off. */
    private static final Duration SILENCE_MOVING = Duration.ofMinutes(2);
    private static final Duration SILENCE_PARKED = Duration.ofMinutes(7);
    /** At 120 km/h a vehicle runs 500 metres in 15 seconds. */
    private static final Duration SAME_MOMENT = Duration.ofSeconds(15);
    private static final int NEAR_METRES = 500;

    /** Last location of the GPS. */
    public record Fix(Instant at, double lat, double lon) {
    }

    /** Compares the phone with the GPS, and starts or extends the time that the phone covers. */
    public GpsTrace check(Position phone) {
        Instant time = phone.recordedAt();
        boolean silent = time.isAfter(lastSignal().plus(parked() ? SILENCE_PARKED : SILENCE_MOVING));
        Boolean near = phoneNear;
        if (fix != null) {
            boolean close = phone.metresTo(fix.lat(), fix.lon()) <= NEAR_METRES;
            boolean comparable = parked() || Duration.between(fix.at(), time).abs().compareTo(SAME_MOMENT) <= 0;
            if (close || (!silent && comparable)) {
                near = close;
            }
        }
        if (!silent || Boolean.FALSE.equals(near)) {
            return new GpsTrace(seenAt, fix, ignition, near, coverFrom, coverUntil);
        }
        boolean sameCover = phoneInUse();
        return new GpsTrace(seenAt, fix, ignition, near,
                sameCover ? coverFrom : time,
                sameCover && coverUntil.isAfter(time) ? coverUntil : time);
    }

    /** True for the time that the phone covers: its points are saved, and late points of the GPS are not. */
    public boolean coveredAt(Instant time) {
        return coverFrom != null && !time.isBefore(coverFrom) && !time.isAfter(coverUntil);
    }

    /** True until the GPS comes back. */
    public boolean phoneInUse() {
        return coverUntil != null && coverUntil.isAfter(lastSignal());
    }

    private boolean parked() {
        return Boolean.FALSE.equals(ignition);
    }

    /** With the engine on only a location counts: the GPS can be connected but without satellites. */
    private Instant lastSignal() {
        if (parked()) {
            return seenAt;
        }
        return fix == null ? Instant.EPOCH : fix.at();
    }
}
