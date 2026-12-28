package com.fleetpulse.gpsgateway.domain.backup;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Duration;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * What the server remembers of the backup phone, to know if it travels in the vehicle (FTW-352).
 *
 * @param aboard whether the phone is in the vehicle; null while nobody knows
 * @param rest   where the phone is, and since when
 * @param left   the stop that it left, until somebody knows in which vehicle
 * @param truck  where the phone took the vehicle for the last time
 * @param asked  where the vehicle was when the server asked the driver; null without an open question
 */
public record PhoneTrace(
        @Nullable Boolean aboard,
        @Nullable Place rest,
        @Nullable Place left,
        @Nullable Place truck,
        @Nullable Place asked,
        @Nullable Instant coverFrom,
        @Nullable Instant coverUntil) {

    public static final PhoneTrace NOTHING = new PhoneTrace(null, null, null, null, null, null, null);

    private static final int NEAR_METRES = 500;
    /** Slower than {@link #DRIVE_KMH} the phone can be in a pocket: the vehicle does not go farther than this. */
    private static final int WALK_METRES = 200;
    private static final int STOP_METRES = 100;
    private static final Duration STOP = Duration.ofMinutes(5);
    private static final double DRIVE_KMH = 10;

    /** True for the time that the phone covers: its points are saved, and late points of the GPS are not. */
    public boolean coveredAt(Instant time) {
        return coverFrom != null && !time.isBefore(coverFrom) && !time.isAfter(coverUntil);
    }

    /** The next session starts without knowing where the phone is. */
    public PhoneTrace forgotten() {
        return new PhoneTrace(null, null, null, truck, null, coverFrom, coverUntil);
    }

    /** With "Yes" the vehicle leaves its place now, and with "No" it goes back to it. */
    public PhoneTrace answered(boolean isAboard) {
        return new PhoneTrace(isAboard, rest, null, isAboard == movedAfterQuestion() ? truck : asked, null,
                coverFrom, coverUntil);
    }

    public boolean movedAfterQuestion() {
        return asked != null && truck != null && !truck.at().isBefore(asked.at());
    }

    /** On the road the GPS compares both. After that, the phone is near the last place of the vehicle or not. */
    public boolean isWith(GpsTrace gps) {
        if (rest == null) {
            return true;
        }
        boolean travels = Boolean.TRUE.equals(aboard) && !gps.parked() && !gps.quietAt(rest.at());
        return travels || lastPlace(gps).within(NEAR_METRES, rest);
    }

    PhoneTrace cover(Instant time, boolean sameCover) {
        return new PhoneTrace(aboard, rest, left, truck, asked,
                sameCover ? coverFrom : time,
                sameCover && coverUntil.isAfter(time) ? coverUntil : time);
    }

    PhoneTrace next(Position position, GpsTrace gps) {
        Place here = Place.of(position);
        boolean drives = speed(position) >= DRIVE_KMH;
        PhoneTrace moved = moved(here, gps.restsWith(truck)).compared(here, drives, gps);
        if (drives && moved.left == null && Boolean.TRUE.equals(moved.aboard)) {
            moved = new PhoneTrace(true, moved.rest, null, here, moved.asked, coverFrom, coverUntil);
        }
        boolean covers = !Boolean.FALSE.equals(moved.aboard) && gps.silentAt(here.at(), moved.truck)
                && moved.lastPlace(gps).within(WALK_METRES, here);
        return covers ? moved.cover(here.at(), gps.phoneInUse()) : moved;
    }

    /** After a stop nobody knows who leaves with the phone, or in which vehicle. */
    private PhoneTrace moved(Place here, boolean engineOff) {
        if (rest != null && rest.within(STOP_METRES, here)) {
            return this;
        }
        boolean longStop = rest == null || !here.at().isBefore(rest.at().plus(STOP));
        Place stop = longStop || engineOff && left == null ? rest : left;
        return new PhoneTrace(aboard, here, rest == null ? here : stop, truck, asked, coverFrom, coverUntil);
    }

    /** The GPS tells if the phone is in the vehicle. When it does not answer, the driver does. */
    private PhoneTrace compared(Place here, boolean drives, GpsTrace gps) {
        if (gps.reportsAt(here.at())) {
            boolean near = gps.fix().within(NEAR_METRES, here);
            boolean together = near && drives && !gps.parked();
            return new PhoneTrace(near, rest, near && !together ? left : null, truck, null, coverFrom, coverUntil);
        }
        if (left == null || !drives || left.within(NEAR_METRES, here) || !gps.quietAt(here.at())) {
            return this;
        }
        Place place = lastPlace(gps);
        boolean silent = gps.silentAt(here.at(), truck);
        boolean fromTruck = left.within(NEAR_METRES, place);
        Place question = silent || fromTruck ? new Place(here.at(), place.lat(), place.lon()) : null;
        return new PhoneTrace(silent && fromTruck, rest, null, truck, question, coverFrom, coverUntil);
    }

    private Place lastPlace(GpsTrace gps) {
        return truck != null && truck.at().isAfter(gps.fix().at()) ? truck : gps.fix();
    }

    /** Some phones send no speed: it comes from the distance and the time. */
    private double speed(Position position) {
        if (position.speedKmh() != null) {
            return position.speedKmh();
        }
        if (rest == null) {
            return 0;
        }
        double seconds = Duration.between(rest.at(), position.recordedAt()).toMillis() / 1000.0;
        return seconds <= 0 ? 0 : position.metresTo(rest.lat(), rest.lon()) / seconds * 3.6;
    }
}
