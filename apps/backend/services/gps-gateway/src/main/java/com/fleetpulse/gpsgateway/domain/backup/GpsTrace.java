package com.fleetpulse.gpsgateway.domain.backup;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * What the server remembers of the GPS of a vehicle and of its backup phone, to know which one gives
 * the location (FTW-289).
 */
public record GpsTrace(Instant seenAt, @Nullable Place fix, @Nullable Boolean ignition, PhoneTrace phone) {

    /** A GPS that never reported: the phone covers from its first point. */
    public static final GpsTrace NOTHING = new GpsTrace(Instant.EPOCH, null, null, PhoneTrace.NOTHING);

    /** The GPS reports every 10 seconds with the engine on. With the engine off it rests up to 31 minutes (FTW-352). */
    private static final Duration SILENCE_MOVING = Duration.ofMinutes(2);
    private static final Duration SILENCE_PARKED = Duration.ofMinutes(40);
    /** At 120 km/h a vehicle runs 500 metres in 15 seconds. */
    private static final Duration SAME_MOMENT = Duration.ofSeconds(15);

    /** The phone sent a position: starts or extends the time that it covers, or asks the driver. */
    public GpsTrace check(Position position) {
        return with(fix == null ? phone.cover(position.recordedAt(), phoneInUse()) : phone.next(position, this));
    }

    public GpsTrace with(PhoneTrace changed) {
        return new GpsTrace(seenAt, fix, ignition, changed);
    }

    /** True until the GPS comes back. */
    public boolean phoneInUse() {
        return phone.coverUntil() != null && phone.coverUntil().isAfter(lastSignal());
    }

    boolean parked() {
        return Boolean.FALSE.equals(ignition);
    }

    boolean reportsAt(Instant time) {
        return fix != null && Duration.between(fix.at(), time).abs().compareTo(SAME_MOMENT) <= 0;
    }

    /** Longer than a GPS of a vehicle that moves. */
    boolean quietAt(Instant time) {
        return time.isAfter(lastSignal().plus(SILENCE_MOVING));
    }

    /** With the engine off the GPS only rests, unless the phone took the truck away after its last report. */
    boolean restsWith(@Nullable Place truck) {
        return parked() && (truck == null || !quietAt(truck.at()));
    }

    boolean silentAt(Instant time, @Nullable Place truck) {
        return quietAt(time) && (!restsWith(truck) || time.isAfter(lastSignal().plus(SILENCE_PARKED)));
    }

    /** With the engine on only a location counts: the GPS can be connected but without satellites. */
    private Instant lastSignal() {
        if (parked()) {
            return seenAt;
        }
        return fix == null ? Instant.EPOCH : fix.at();
    }
}
