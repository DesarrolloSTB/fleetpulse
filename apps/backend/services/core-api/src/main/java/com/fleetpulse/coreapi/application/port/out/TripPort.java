package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.trip.RouteAhead;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripLine;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;

/** Trips and their links; {@code subject} limits a read to the vehicles that the user sees. */
public interface TripPort {
    /** Adds the routes to the open trip of the vehicle, or makes a new trip with them. */
    Trip plan(UUID account, UUID vehicle, List<TripRoute> routes);
    List<Trip> list(String subject, @Nullable String status);
    /** The routes that started in the range, inside their trips. The newest trip is first. */
    List<Trip> listBetween(String subject, @Nullable String status, Instant from, Instant to);
    Trip get(String subject, UUID id);
    List<TripLink> links(String subject, UUID id);
    /** Sends the link to the customer of the route. False when it was sent less than five minutes ago. */
    boolean emailLink(UUID route);
    /** The planned lines of these routes, without the ones that the user does not see. */
    List<TripLine> lines(String subject, List<UUID> routes, int points);
    List<Trip> active();
    /** Changes one trip and saves it. Two changes of the same trip wait for each other. */
    Trip change(UUID id, UnaryOperator<Trip> change);
    void endOldArrivals(OffsetDateTime cutoff);
    /** The routes that somebody drives now, with their planned roads. */
    List<RouteAhead> onTheWay();
    /** When a route arrives, or nothing when it is not known. */
    void expectArrival(UUID route, @Nullable OffsetDateTime arrival);
    /** The routes that arrived before this time and have no totals yet. */
    List<FinishedRoute> toMeasure(OffsetDateTime arrivedBefore);
    /** Saves the totals of a route, empty when it has no positions. It is not measured again. */
    void measured(UUID route, @Nullable Double distanceKm, @Nullable Double movingMinutes);
}
