package com.fleetpulse.coreapi.domain.alert;

import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Pure alert decisions for one vehicle. */
public final class AlertPolicy {
    private static final Duration NO_SIGNAL_DELAY = Duration.ofMinutes(5);
    private static final int OFF_ROUTE_METRES = 500;
    private static final int LOW_BATTERY_PERCENT = 15;
    /** Higher than the opening limit, so a battery near 15% does not open and close the alert many times. */
    private static final int CHARGED_PERCENT = 25;

    public Decision evaluate(MonitoredVehicle vehicle, @Nullable LiveState live, Instant now) {
        boolean watch = vehicle.watch();
        boolean armed = vehicle.armed();
        var openAlerts = vehicle.openTypes();
        Map<AlertType, Change> changes = new EnumMap<>(AlertType.class);
        changes.put(AlertType.NO_SIGNAL, noSignal(live, openAlerts.contains(AlertType.NO_SIGNAL), now));
        changes.put(AlertType.OVER_SPEED, overSpeed(live, vehicle.speedLimit(),
                openAlerts.contains(AlertType.OVER_SPEED), now));
        changes.put(AlertType.OFF_ROUTE, offRoute(vehicle.route(), live,
                openAlerts.contains(AlertType.OFF_ROUTE), now));
        changes.put(AlertType.LOW_BATTERY, lowBattery(live, openAlerts.contains(AlertType.LOW_BATTERY), now));
        boolean nextArmed = watch && (armed || (live != null && Boolean.FALSE.equals(live.ignition())));
        changes.put(AlertType.ENGINE_ON, engine(watch, armed, live, openAlerts.contains(AlertType.ENGINE_ON), now));
        return new Decision(changes, nextArmed);
    }

    private static Change noSignal(@Nullable LiveState live, boolean open, Instant now) {
        if (live == null) return Change.keep();
        if (live.status() != VehicleStatus.NO_SIGNAL) return open ? Change.close() : Change.keep();
        Instant startsAt = live.signalAt().plus(NO_SIGNAL_DELAY);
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

    /** Without a route there is no trip in progress, or its route is only a straight line. */
    private static Change offRoute(@Nullable LineString route, @Nullable LiveState live, boolean open, Instant now) {
        if (route == null) return open ? Change.close() : Change.keep();
        if (live == null || live.status() != VehicleStatus.ONLINE) return Change.keep();
        long metres = Math.round(GeoDistance.metresToLine(live.lat(), live.lon(), route));
        if (metres <= OFF_ROUTE_METRES) return open ? Change.close() : Change.keep();
        return open ? Change.keep() : Change.open(metres + " m from the route", now);
    }

    private static Change lowBattery(@Nullable LiveState live, boolean open, Instant now) {
        if (live == null || live.status() == VehicleStatus.NO_SIGNAL
                || live.status() == VehicleStatus.TRACKING_STOPPED) return Change.keep();
        Integer battery = live.battery();
        boolean unplugged = Boolean.FALSE.equals(live.powered());
        if (unplugged || (battery != null && battery <= LOW_BATTERY_PERCENT)) {
            return open ? Change.keep() : Change.open(
                    unplugged ? "GPS without power from the vehicle" : "Battery at " + battery + "%", now);
        }
        return open && (battery == null || battery >= CHARGED_PERCENT) ? Change.close() : Change.keep();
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
