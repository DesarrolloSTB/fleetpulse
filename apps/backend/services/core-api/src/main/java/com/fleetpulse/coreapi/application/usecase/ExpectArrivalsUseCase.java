package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteAhead;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDailyStats;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Saves when each trip of now arrives. Without signal, or far from its road, it saves nothing (FTW-377). */
public record ExpectArrivalsUseCase(TripPort trips, LiveStatePort positions, VehicleHistoryPort history, Clock clock) {
    private static final Logger log = LoggerFactory.getLogger(ExpectArrivalsUseCase.class);
    /** The real speed of a trip is the one of its last hours. */
    private static final int RECENT_HOURS = 2;

    public void execute() {
        var now = OffsetDateTime.now(clock);
        for (RouteAhead route : trips.onTheWay()) {
            try {
                var arrival = positions.findLiveState(route.vehicleId(), now.toInstant())
                        .filter(state -> MonitorTripsUseCase.isKnown(state, now))
                        .flatMap(state -> minutesLeft(route, state, now))
                        .map(minutes -> now.plusSeconds(Math.round(minutes * 60)));
                trips.expectArrival(route.id(), arrival.orElse(null));
            } catch (RuntimeException failure) {
                log.warn("Could not calculate the arrival of the trip route {}", route.id(), failure);
            }
        }
    }

    private Optional<Double> minutesLeft(RouteAhead route, LiveState state, OffsetDateTime now) {
        var recent = now.minusHours(RECENT_HOURS);
        var from = route.startedAt().isAfter(recent) ? route.startedAt() : recent;
        var driven = new VehicleStatsCalculator();
        history.stream(route.accountId(), route.vehicleId(), from.toInstant(), now.toInstant(), now.toInstant(), driven::accept);
        var days = driven.result();
        return route.minutesLeft(new Place(null, state.lat(), state.lon()),
                days.stream().mapToDouble(VehicleDailyStats::distanceKm).sum(),
                days.stream().mapToDouble(VehicleDailyStats::movingMinutes).sum());
    }
}
