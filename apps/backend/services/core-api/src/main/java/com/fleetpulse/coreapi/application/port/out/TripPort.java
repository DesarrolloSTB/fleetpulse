package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Trips and their links; {@code subject} limits each call to the vehicles that the user sees. */
public interface TripPort {
    Trip plan(UUID account, UUID vehicle, UUID customer, UUID route, String token, String subject);
    List<Trip> list(String subject, @Nullable String status);
    Trip get(String subject, UUID id);
    Trip start(String subject, UUID id);
    Trip end(String subject, UUID id);
    Trip arrive(String subject, UUID id, @Nullable LiveState position, boolean far);
    TripLink link(String subject, UUID id);

    List<Trip> active();
    void observe(Trip trip, LiveState position, boolean near, boolean arrived, OffsetDateTime now);
    void endOldArrivals(OffsetDateTime cutoff);
}
