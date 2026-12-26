package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDailyStats;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Saves the real kilometers and the time moving of each route that arrived (FTW-308). */
public record MeasureTripsUseCase(TripPort trips, VehicleHistoryPort history, Clock clock) {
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
        history.stream(route.accountId(), route.vehicleId(), route.startedAt().toInstant(), route.arrivedAt().toInstant(),
                now, calculator::accept);
        // A trip that passes midnight has two days.
        var days = calculator.result();
        if (days.isEmpty()) {
            trips.measured(route.id(), null, null);
            return;
        }
        trips.measured(route.id(), days.stream().mapToDouble(VehicleDailyStats::distanceKm).sum(),
                days.stream().mapToDouble(VehicleDailyStats::movingMinutes).sum());
    }
}
