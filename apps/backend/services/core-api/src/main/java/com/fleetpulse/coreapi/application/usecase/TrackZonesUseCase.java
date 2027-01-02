package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.ZoneVisitPort;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.zone.TrackedVehicle;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneVisit;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Follows which vehicles enter and leave the zones of their account (FTW-376). */
public class TrackZonesUseCase {
    private static final Logger log = LoggerFactory.getLogger(TrackZonesUseCase.class);
    /** An older position was sent late, after a time without signal: it is saved, and it does not ring. */
    private static final Duration LATE = Duration.ofMinutes(5);

    private final ZoneVisitPort visits;
    private final LiveStatePort liveStates;
    private final AlertPort alerts;
    private final Clock clock;

    public TrackZonesUseCase(ZoneVisitPort visits, LiveStatePort liveStates, AlertPort alerts, Clock clock) {
        this.visits = visits;
        this.liveStates = liveStates;
        this.alerts = alerts;
        this.clock = clock;
    }

    public void execute() {
        var zones = visits.findZones().stream().collect(Collectors.groupingBy(Zone::accountId));
        if (zones.isEmpty()) return;
        var open = visits.findOpen();
        Instant now = clock.instant();
        for (var vehicle : visits.findVehicles()) {
            try {
                liveStates.findLiveState(vehicle.id(), now).ifPresent(live ->
                        zones.getOrDefault(vehicle.accountId(), List.of()).forEach(zone -> follow(zone, vehicle,
                                find(open, zone, vehicle), live, now)));
            } catch (RuntimeException e) {
                log.warn("Zone check failed vehicle={}", vehicle.id(), e);
            }
        }
    }

    private void follow(Zone zone, TrackedVehicle vehicle, @Nullable ZoneVisit visit,
                        LiveState live, Instant now) {
        Instant at = live.recordedAt();
        switch (zone.next(visit, live.lat(), live.lon(), at)) {
            case ALREADY_INSIDE -> visits.open(new ZoneVisit(zone.id(), vehicle.id(), at, true));
            case FIRST_INSIDE -> visits.open(new ZoneVisit(zone.id(), vehicle.id(), at, false));
            case ENTERED -> {
                if (visits.confirm(visit)) tell(zone, vehicle, true, visit.enteredAt(), live, now);
            }
            case ONLY_TOUCHED -> visits.forget(visit);
            case LEFT -> {
                if (visits.close(visit, at)) tell(zone, vehicle, false, at, live, now);
            }
            case NOTHING -> { }
        }
    }

    private void tell(Zone zone, TrackedVehicle vehicle, boolean entered, Instant at,
                      LiveState live, Instant now) {
        boolean late = live.recordedAt().isBefore(now.minus(LATE));
        if (late || zone.notice() == null || !zone.notice().wants(entered, at)) return;
        alerts.note(vehicle.accountId(), vehicle.id(), entered ? AlertType.ZONE_ENTERED : AlertType.ZONE_LEFT,
                zone.name(), at, live);
    }

    private static @Nullable ZoneVisit find(List<ZoneVisit> open, Zone zone, TrackedVehicle vehicle) {
        return open.stream().filter(v -> v.zoneId().equals(zone.id()) && v.vehicleId().equals(vehicle.id()))
                .findFirst().orElse(null);
    }
}
