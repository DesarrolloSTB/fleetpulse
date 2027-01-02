package com.fleetpulse.coreapi.adapters.out.persistence;

import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.ROUTE_NOT_FOUND;
import static java.util.function.Function.identity;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;
import static java.util.stream.Collectors.toMap;

import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteFacts;
import com.fleetpulse.coreapi.domain.trip.RouteProgress;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import com.fleetpulse.coreapi.domain.trip.TripStatus;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Reads and writes the rows of a trip and its routes. The planned line stays in the database: it can be long. */
record TripRows(JdbcClient jdbc, TripNotices notices) {

    /** The places and the line of the saved route r, in the direction of the trip. */
    private static final String PATH = """
            r.id AS route, CASE WHEN :reversed THEN r.destination ELSE r.origin END AS origin,
            CASE WHEN :reversed THEN r.origin ELSE r.destination END AS destination,
            CASE WHEN :reversed THEN jsonb_set(r.geometry, '{coordinates}', (
                SELECT jsonb_agg(point ORDER BY n DESC)
                FROM jsonb_array_elements(r.geometry->'coordinates') WITH ORDINALITY AS line (point, n)
            )) ELSE r.geometry END AS geometry, r.duration_min AS minutes
            """;

    /** Reads the trips of a query with their routes, in only one more query. */
    List<Trip> read(JdbcClient.StatementSpec query) {
        List<TripRow> trips = query.query(TripRow.class).list();
        if (trips.isEmpty()) return List.of();
        Map<UUID, List<TripRoute>> routes = jdbc.sql("""
                SELECT r.id, r.trip_id, r.saved_route_id, r.reversed, r.customer_id, c.name AS customer_name, r.origin,
                       r.destination, r.status, r.near_origin_since, r.started_at, r.near_destination_since, r.arrived_at,
                       r.arrived_position, r.arrived_far, r.driver_name, r.distance_km, r.moving_minutes, r.added_by,
                       CASE WHEN r.status = 'ACTIVE' THEN r.expected_arrival END AS expected_arrival
                FROM trip_route r LEFT JOIN customer c ON c.id = r.customer_id
                WHERE r.trip_id IN (:trips) ORDER BY r.position
                """).param("trips", trips.stream().map(TripRow::id).toList()).query(RouteRow.class).list().stream()
                .collect(groupingBy(RouteRow::tripId, mapping(RouteRow::toRoute, toList())));
        return trips.stream().map(trip -> trip.toTrip(routes.getOrDefault(trip.id(), List.of()))).toList();
    }

    void save(Trip before, Trip after) {
        jdbc.sql("""
                UPDATE trip SET status = :status, started_at = :started, arrived_at = :arrived, ended_at = :ended WHERE id = :id
                """).param("id", after.id()).param("status", after.status().name()).param("started", after.startedAt())
                .param("arrived", after.arrivedAt()).param("ended", after.endedAt()).update();
        saveRoutes(after.id(), before.routes(), after.routes());
        var active = before.first(RouteStatus.ACTIVE);
        if (active.isEmpty()) after.first(RouteStatus.ACTIVE).ifPresent(route -> {
            keepDriver(after, route);
            notices.routeStarted(route);
        });
        active.flatMap(current -> after.routes().stream()
                        .filter(route -> route.id().equals(current.id()) && route.progress().arrivedFar()).findFirst())
                .ifPresent(route -> notices.arrivedFar(after, route));
    }

    /** A copy of the name: the vehicle can have another driver tomorrow. */
    private void keepDriver(Trip trip, TripRoute route) {
        jdbc.sql("""
                UPDATE trip_route SET driver_name = (
                    SELECT p.name FROM vehicle v JOIN user_profile p ON p.id = v.driver_id WHERE v.id = ?) WHERE id = ?
                """).params(trip.vehicleId(), route.id()).update();
    }

    void saveRoutes(UUID trip, List<TripRoute> before, List<TripRoute> after) {
        List<UUID> kept = after.stream().map(TripRoute::id).toList();
        Map<UUID, TripRoute> saved = before.stream().collect(toMap(TripRoute::id, identity()));
        saved.keySet().stream().filter(id -> !kept.contains(id))
                .forEach(id -> jdbc.sql("DELETE FROM trip_route WHERE id = ?").param(id).update());
        for (int i = 0; i < after.size(); i++) {
            TripRoute route = after.get(i);
            TripRoute old = saved.get(route.id());
            if (old == null) insert(trip, route, i + 1);
            else {
                update(route, i + 1);
                if (!route.hasPathOf(old)) correctPath(route);
            }
        }
        after.stream().map(TripRoute::customerId).filter(Objects::nonNull).distinct().forEach(customer -> jdbc.sql("""
                INSERT INTO share_link (token, kind, trip_id, customer_id, expires_at)
                VALUES (?, 'TRIP', ?, ?, now() + interval '90 days')
                ON CONFLICT (trip_id, customer_id) WHERE kind = 'TRIP' DO NOTHING
                """).params(ManageVehicleShareLinksUseCase.randomToken(), trip, customer).update());
    }

    private void insert(UUID trip, TripRoute route, int position) {
        int inserted = jdbc.sql("""
                INSERT INTO trip_route (id, trip_id, position, saved_route_id, origin, destination, planned_geometry,
                                        planned_minutes, reversed, customer_id, status, added_by)
                SELECT :id, :trip, :position, p.*, :reversed, :customer, 'PLANNED', :addedBy
                FROM (SELECT %s FROM saved_route r WHERE r.id = :route) p
                """.formatted(PATH)).param("id", route.id()).param("trip", trip).param("position", position)
                .param("reversed", route.reversed()).param("customer", route.customerId(), Types.OTHER)
                .param("route", route.savedRouteId()).param("addedBy", route.facts().addedBy(), Types.VARCHAR).update();
        if (inserted == 0) throw new TripRejected(ROUTE_NOT_FOUND);
    }

    /** Off route counts again from the new road, and a question about another way of the old one makes no sense (FTW-361). */
    private void correctPath(TripRoute route) {
        jdbc.sql("""
                UPDATE trip_route t SET saved_route_id = p.route, origin = p.origin, destination = p.destination,
                    planned_geometry = p.geometry, planned_minutes = p.minutes, reversed = :reversed, reached_road = FALSE,
                    expected_arrival = NULL
                FROM (SELECT %s FROM saved_route r WHERE r.id = :route) p WHERE t.id = :id
                """.formatted(PATH)).param("id", route.id()).param("reversed", route.reversed())
                .param("route", route.savedRouteId()).update();
        jdbc.sql("DELETE FROM route_way WHERE trip_route_id = ? AND name IS NULL").param(route.id()).update();
    }

    private void update(TripRoute route, int position) {
        RouteProgress progress = route.progress();
        Place arrived = progress.arrivedPosition();
        jdbc.sql("""
                UPDATE trip_route SET position = :position, status = :status, near_origin_since = :nearOrigin,
                    started_at = :started, near_destination_since = :nearDestination, arrived_at = :arrived,
                    arrived_position = CAST(:arrivedPosition AS jsonb), arrived_far = :far, customer_id = :customer
                WHERE id = :id
                """).param("id", route.id()).param("customer", route.customerId(), Types.OTHER).param("position", position)
                .param("status", progress.status().name())
                .param("nearOrigin", progress.nearOriginSince()).param("started", progress.startedAt())
                .param("nearDestination", progress.nearDestinationSince()).param("arrived", progress.arrivedAt())
                .param("arrivedPosition", arrived == null ? null : RouteJson.writePlace(arrived), Types.VARCHAR)
                .param("far", progress.arrivedFar()).update();
    }

    record TripRow(UUID id, UUID vehicleId, String vehiclePlate, TripStatus status, OffsetDateTime createdAt,
                   @Nullable OffsetDateTime startedAt, @Nullable OffsetDateTime arrivedAt, @Nullable OffsetDateTime endedAt) {
        Trip toTrip(List<TripRoute> routes) {
            return new Trip(id, vehicleId, vehiclePlate, status, createdAt, startedAt, arrivedAt, endedAt, routes);
        }
    }

    record RouteRow(UUID id, UUID tripId, @Nullable UUID savedRouteId, boolean reversed, @Nullable UUID customerId,
                    @Nullable String customerName, String origin, String destination, RouteStatus status,
                    @Nullable OffsetDateTime nearOriginSince, @Nullable OffsetDateTime startedAt,
                    @Nullable OffsetDateTime nearDestinationSince, @Nullable OffsetDateTime arrivedAt,
                    @Nullable String arrivedPosition, boolean arrivedFar, @Nullable String driverName,
                    @Nullable Double distanceKm, @Nullable Double movingMinutes, @Nullable String addedBy,
                    @Nullable OffsetDateTime expectedArrival) {
        TripRoute toRoute() {
            return new TripRoute(id, savedRouteId, reversed, customerId, customerName, RouteJson.readPlace(origin),
                    RouteJson.readPlace(destination), new RouteProgress(status, nearOriginSince, startedAt, nearDestinationSince,
                    arrivedAt, arrivedPosition == null ? null : RouteJson.readPlace(arrivedPosition), arrivedFar),
                    new RouteFacts(driverName, distanceKm, movingMinutes, addedBy, expectedArrival));
        }
    }
}
