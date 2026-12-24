package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Applies the last position of each vehicle to its trip, and ends a trip 24 hours after its arrival. */
public record MonitorTripsUseCase(TripPort trips, LiveStatePort positions, Clock clock) {
    private static final Logger log = LoggerFactory.getLogger(MonitorTripsUseCase.class);

    public void execute() {
        var now = OffsetDateTime.now(clock);
        trips.endOldArrivals(now.minusHours(24));
        for (Trip trip : trips.active()) {
            try {
                positions.findLiveState(trip.vehicleId(), now.toInstant()).filter(state -> isKnown(state, now))
                        .ifPresent(state -> observe(trip, new Place(null, state.lat(), state.lon()), now));
            } catch (RuntimeException failure) {
                log.warn("Could not monitor trip {}", trip.id(), failure);
            }
        }
    }

    /** A parked tracker sends a position only from time to time, and the vehicle is still there. */
    private static boolean isKnown(LiveState state, OffsetDateTime now) {
        return state.status() == VehicleStatus.PARKED || state.recordedAt().isAfter(now.minusMinutes(2).toInstant());
    }

    private void observe(Trip trip, Place position, OffsetDateTime now) {
        if (trip.observe(position, now) == trip) return;
        Trip changed = trips.change(trip.id(), current -> current.observe(position, now));
        var before = trip.routes().stream().map(TripRoute::status).toList();
        var after = changed.routes().stream().map(TripRoute::status).toList();
        if (!after.equals(before)) log.info("Trip {} changed its routes from {} to {}", trip.id(), before, after);
    }
}
