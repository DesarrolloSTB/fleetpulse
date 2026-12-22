package com.fleetpulse.coreapi.domain.alert;

import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** Pure alert decisions for one vehicle. */
public final class AlertPolicy {
    private static final Duration NO_SIGNAL_DELAY = Duration.ofMinutes(5);

    public Decision evaluate(boolean watch, boolean armed, int speedLimit, @Nullable LiveState live,
            Set<AlertType> openAlerts, Instant now) {
        Map<AlertType, Change> changes = new EnumMap<>(AlertType.class);
        changes.put(AlertType.NO_SIGNAL, noSignal(live, openAlerts.contains(AlertType.NO_SIGNAL), now));
        changes.put(AlertType.OVER_SPEED, overSpeed(live, speedLimit, openAlerts.contains(AlertType.OVER_SPEED), now));
        boolean nextArmed = watch && (armed || (live != null && Boolean.FALSE.equals(live.ignition())));
        changes.put(AlertType.ENGINE_ON, engine(watch, armed, live, openAlerts.contains(AlertType.ENGINE_ON), now));
        return new Decision(changes, nextArmed);
    }

    private static Change noSignal(@Nullable LiveState live, boolean open, Instant now) {
        if (live == null) return Change.keep();
        if (live.status() != VehicleStatus.NO_SIGNAL) return open ? Change.close() : Change.keep();
        Instant startsAt = live.recordedAt().plus(NO_SIGNAL_DELAY);
        return !startsAt.isAfter(now) && !open
                ? Change.open("No signal for 5 minutes", startsAt) : Change.keep();
    }

    private static Change overSpeed(@Nullable LiveState live, int limit, boolean open, Instant now) {
        if (live == null || (live.status() != VehicleStatus.ONLINE && live.status() != VehicleStatus.PARKED)
                || live.speed() == null) return Change.keep();
        if (live.speed() <= limit) return open ? Change.close() : Change.keep();
        return !open && live.status() == VehicleStatus.ONLINE
                ? Change.open(Math.round(live.speed()) + " km/h", now) : Change.keep();
    }

    private static Change engine(boolean watch, boolean armed, @Nullable LiveState live, boolean open, Instant now) {
        if (!watch) return open ? Change.close() : Change.keep();
        if (live == null || live.ignition() == null) return Change.keep();
        if (!live.ignition()) return open ? Change.close() : Change.keep();
        return armed && !open ? Change.open("Engine on while watched", now) : Change.keep();
    }

    public enum Action { OPEN, CLOSE, KEEP }

    public record Change(Action action, @Nullable String value, @Nullable Instant startedAt) {
        static Change keep() { return new Change(Action.KEEP, null, null); }
        static Change close() { return new Change(Action.CLOSE, null, null); }
        static Change open(String value, Instant startedAt) { return new Change(Action.OPEN, value, startedAt); }
    }

    public record Decision(Map<AlertType, Change> changes, boolean armed) { }
}
