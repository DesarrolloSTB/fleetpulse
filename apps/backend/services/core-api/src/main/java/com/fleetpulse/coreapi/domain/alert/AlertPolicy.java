package com.fleetpulse.coreapi.domain.alert;

import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Pure alert decisions for one vehicle. The web app has the Spanish of these texts in alertValue.ts (FTW-351). */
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
        var road = vehicle.road();
        Long metres = metresToRoad(road, live);
        boolean reached = road != null && (road.reached() || (metres != null && metres <= OFF_ROUTE_METRES));
        changes.put(AlertType.OFF_ROUTE, offRoute(road, metres, reached,
                openAlerts.contains(AlertType.OFF_ROUTE), now));
        changes.put(AlertType.LOW_BATTERY, lowBattery(live, openAlerts.contains(AlertType.LOW_BATTERY), now));
        changes.put(AlertType.POWER_CUT, powerCut(live, openAlerts.contains(AlertType.POWER_CUT), now));
        // A person can turn Watch on during a trip: it starts when the vehicle is parked.
        boolean nextArmed = watch && (armed || (live != null && Boolean.FALSE.equals(live.ignition()) && !isTowed(live)));
        changes.put(AlertType.ENGINE_ON, watched(watch, armed && live != null && Boolean.TRUE.equals(live.ignition()),
                "Engine on while watched", openAlerts.contains(AlertType.ENGINE_ON), now));
        changes.put(AlertType.MOVED, watched(watch, armed && live != null && isTowed(live),
                "Moved with the engine off", openAlerts.contains(AlertType.MOVED), now));
        return new Decision(changes, nextArmed, reached);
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

    private static @Nullable Long metresToRoad(@Nullable PlannedRoad road, @Nullable LiveState live) {
        if (road == null || live == null || live.status() != VehicleStatus.ONLINE) return null;
        return Math.round(GeoDistance.metresToNearest(live.lat(), live.lon(), road.lines()));
    }

    /**
     * Without a road there is no trip in progress, or its route is only a straight line. A route can start far
     * from its first place: the vehicle leaves the road only after it was on it (FTW-251).
     */
    private static Change offRoute(@Nullable PlannedRoad road, @Nullable Long metres, boolean reached, boolean open,
                                   Instant now) {
        if (road == null) return open ? Change.close() : Change.keep();
        if (metres == null) return Change.keep();
        if (metres <= OFF_ROUTE_METRES) return open ? Change.close() : Change.keep();
        return open || !reached ? Change.keep() : Change.open(metres + " m from the route", now);
    }

    private static Change lowBattery(@Nullable LiveState live, boolean open, Instant now) {
        if (live == null || isSilent(live)) return Change.keep();
        Integer battery = live.battery();
        if (battery != null && battery <= LOW_BATTERY_PERCENT) {
            return open ? Change.keep() : Change.open("Battery at " + battery + "%", now);
        }
        return open && (battery == null || battery >= CHARGED_PERCENT) ? Change.close() : Change.keep();
    }

    /** A phone does not know the power of the vehicle (null), so it does not close the alert of the GPS (FTW-278). */
    private static Change powerCut(@Nullable LiveState live, boolean open, Instant now) {
        if (live == null || live.powered() == null || isSilent(live)) return Change.keep();
        if (live.powered()) return open ? Change.close() : Change.keep();
        return open ? Change.keep() : Change.open("It works with its own battery", now);
    }

    private static boolean isSilent(LiveState live) {
        return live.status() == VehicleStatus.NO_SIGNAL || live.status() == VehicleStatus.TRACKING_STOPPED;
    }

    /** The engine of a phone is not known (null): the driver can walk with it. */
    private static boolean isTowed(LiveState live) {
        return Boolean.FALSE.equals(live.ignition()) && live.movement() != null && live.movement().moving();
    }

    /** Only Watch off closes it: the vehicle can be far away with its engine off again (FTW-313). */
    private static Change watched(boolean watch, boolean happens, String text, boolean open, Instant now) {
        if (!watch) return open ? Change.close() : Change.keep();
        return happens && !open ? Change.open(text, now) : Change.keep();
    }

    public enum Action { OPEN, CLOSE, KEEP }

    public record Change(Action action, @Nullable String value, @Nullable Instant startedAt) {
        static Change keep() { return new Change(Action.KEEP, null, null); }
        static Change close() { return new Change(Action.CLOSE, null, null); }
        static Change open(String value, Instant startedAt) { return new Change(Action.OPEN, value, startedAt); }
    }

    /** {@code reachedRoad}: the vehicle is or was on the road of its route in progress. */
    public record Decision(Map<AlertType, Change> changes, boolean armed, boolean reachedRoad) { }
}
