package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.RouteWayPort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.trip.DrivenRoad;
import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDailyStats;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Saves the real kilometers and the time moving of each route that arrived (FTW-308), and its road when it is new (FTW-335). */
public record MeasureTripsUseCase(TripPort trips, VehicleHistoryPort history, RouteWayPort ways,
                                  Clock clock) {
    private static final Logger log = LoggerFactory.getLogger(MeasureTripsUseCase.class);
    /** A device without internet sends its last positions late. */
    private static final int WAIT_MINUTES = 5;

    public void execute() {
        var now = OffsetDateTime.now(clock);
        for (FinishedRoute route : trips.toMeasure(now.minusMinutes(WAIT_MINUTES))) {
            try {
                measure(route, now.toInstant());
            } catch (RuntimeException failure) {
                log.warn("Could not measure the trip route {}", route.id(), failure);
            }
        }
    }

    private void measure(FinishedRoute route, Instant now) {
        var calculator = new VehicleStatsCalculator();
        var road = new DrivenRoad(route.routeId() == null ? List.of() : ways.knownRoads(route.id()));
        history.stream(route.accountId(), route.vehicleId(), route.startedAt().toInstant(), route.arrivedAt().toInstant(),
                now, point -> {
                    calculator.accept(point);
                    road.accept(point.lat().doubleValue(), point.lon().doubleValue());
                });
        // A trip that passes midnight has two days.
        var days = calculator.result();
        if (days.isEmpty()) {
            trips.measured(route.id(), null, null);
            return;
        }
        double km = days.stream().mapToDouble(VehicleDailyStats::distanceKm).sum();
        if (road.isOtherWay()) ways.found(route, road.line(route.reversed()), km);
        trips.measured(route.id(), km,
                days.stream().mapToDouble(VehicleDailyStats::movingMinutes).sum());
    }
}
