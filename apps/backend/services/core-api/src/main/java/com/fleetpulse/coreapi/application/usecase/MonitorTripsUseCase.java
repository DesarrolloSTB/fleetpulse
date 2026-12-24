package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.domain.trip.GeoDistance;
import com.fleetpulse.coreapi.domain.trip.Trip;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Marks a trip as arrived after 3 minutes near its destination, and ends it 24 hours later. */
public record MonitorTripsUseCase(TripPort trips, LiveStatePort positions, Clock clock) {
    private static final Logger log = LoggerFactory.getLogger(MonitorTripsUseCase.class);

    public void execute() {
        var now = OffsetDateTime.now(clock);
        trips.endOldArrivals(now.minusHours(24));
        for (Trip trip : trips.active()) {
            try {
                observe(trip, now);
            } catch (RuntimeException failure) {
                log.warn("Could not monitor trip {}", trip.id(), failure);
            }
        }
    }

    private void observe(Trip trip, OffsetDateTime now) {
        var point = positions.findLiveState(trip.vehicleId(), now.toInstant())
                .filter(p -> p.recordedAt().isAfter(now.minusMinutes(2).toInstant())).orElse(null);
        if (point == null) return;
        boolean near = GeoDistance.metres(point.lat(), point.lon(), trip.destinationLat(), trip.destinationLon()) < 200;
        var since = trip.nearDestinationSince();
        boolean arrived = near && since != null && !since.isAfter(now.minusMinutes(3));
        if (arrived || near != (since != null)) trips.observe(trip, point, near, arrived, now);
    }
}
