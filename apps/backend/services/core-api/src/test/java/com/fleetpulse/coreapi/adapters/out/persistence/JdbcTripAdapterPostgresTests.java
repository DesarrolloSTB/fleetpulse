package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.*;

import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class JdbcTripAdapterPostgresTests extends TripPostgresFixture {
    @Test
    void rejectsForeignVehicleAndHidesTripFromUnassignedDriver() {
        assertThatThrownBy(() -> trips.plan(f.accountA, f.vehicleB1, List.of(leg()))).hasMessage("VEHICLE_NOT_FOUND");
        for (String table : List.of("trip", "trip_route", "share_link")) {
            assertThat(jdbc.sql("SELECT count(*) FROM " + table).query(Integer.class).single()).isZero();
        }
        var trip = trips.plan(f.accountA, f.vehicleA2, List.of(leg()));
        assertThatThrownBy(() -> trips.get("driver-a", trip.id())).hasMessage("TRIP_NOT_FOUND");
    }

    @Test
    void endsOnlyOldArrivals() {
        var old = plan(leg()).id();
        trips.change(old, t -> t.start(now.minusDays(2)));
        trips.change(old, t -> t.arrive(null, now.minusDays(1)));
        var recent = plan(leg()).id();
        trips.change(recent, t -> t.start(now));
        trips.change(recent, t -> t.arrive(null, now));
        trips.endOldArrivals(now.minusDays(1));
        assertThat(trips.get("admin-a", old).status().name()).isEqualTo("ENDED");
        assertThat(trips.get("admin-a", recent).status().name()).isEqualTo("ARRIVED");
    }

    @Test
    void listsEveryTripThatStartedInTheRangeForEachUser() {
        var from = now.minusDays(1);
        var first = started(f.vehicleA1, from);
        started(f.vehicleA1, from.minusSeconds(1));
        started(f.vehicleA1, now);
        plan(leg());
        for (int i = 0; i < 100; i++) started(f.vehicleA2, from.plusMinutes(1));

        assertThat(trips.listBetween("admin-a", null, from.toInstant(), now.toInstant())).hasSize(101)
                .last().extracting(Trip::id).isEqualTo(first);
        assertThat(trips.listBetween("owner-a", null, from.toInstant(), now.toInstant()))
                .extracting(Trip::id).containsExactly(first);
        assertThat(trips.listBetween("admin-a", "ACTIVE", from.toInstant(), now.toInstant())).isEmpty();
        assertThat(trips.listBetween("admin-b", null, from.toInstant(), now.toInstant())).isEmpty();
    }

    private UUID started(UUID vehicle, OffsetDateTime at) {
        var id = trips.plan(f.accountA, vehicle, List.of(leg())).id();
        trips.change(id, trip -> trip.start(at));
        trips.change(id, trip -> trip.end(at));
        return id;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void simultaneousStartsHaveOneWinner(boolean sameTrip) throws Exception {
        var first = plan(leg()).id();
        var second = sameTrip ? first : jdbc.sql("""
                INSERT INTO trip (vehicle_id, status) VALUES (?, 'PLANNED') RETURNING id
                """).param(f.vehicleA1).query(UUID.class).single();
        if (!sameTrip) trips.change(second, trip -> trip.add(List.of(leg())));
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var one = pool.submit(startTogether(first, barrier));
            var two = pool.submit(startTogether(second, barrier));
            assertThat(List.of(one.get(), two.get())).containsExactlyInAnyOrder("ACTIVE",
                    sameTrip ? "UNCHANGED" : "VEHICLE_HAS_ACTIVE_TRIP");
        }
        assertThat(trips.active()).hasSize(1);
    }

    private Callable<String> startTogether(UUID id, CyclicBarrier barrier) {
        return () -> {
            barrier.await(10, TimeUnit.SECONDS);
            var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
            try {
                return transaction.execute(status -> {
                    boolean[] changed = {false};
                    trips.change(id, trip -> {
                        var started = trip.start(now);
                        changed[0] = started != trip;
                        return started;
                    });
                    return changed[0] ? "ACTIVE" : "UNCHANGED";
                });
            } catch (TripRejected failure) {
                return failure.getMessage();
            }
        };
    }

    @Test
    void planningWaitsForAnArchiveInProgress() throws Exception {
        var registry = new JdbcVehicleRegistryAdapter(jdbc, new JdbcShareLinkAdapter(jdbc));
        try (var pool = Executors.newSingleThreadExecutor()) {
            var planned = new TransactionTemplate(new DataSourceTransactionManager(source)).execute(status ->
                    registry.withLockedAccount(f.accountA, () -> {
                        var attempt = pool.submit(() -> trips.plan(f.accountA, f.vehicleA2, List.of(leg())));
                        assertThatThrownBy(() -> attempt.get(1, TimeUnit.SECONDS)).isInstanceOf(TimeoutException.class);
                        assertThat(registry.archive(f.accountA, f.vehicleA2)).isTrue();
                        return attempt;
                    }));
            assertThatThrownBy(() -> planned.get(10, TimeUnit.SECONDS)).hasRootCauseMessage("VEHICLE_NOT_FOUND");
        }
        assertThat(registry.hasBlockingTrips(f.vehicleA2)).isFalse();
    }

    @Test
    void reversedRouteStartsAtTheSavedDestination() {
        var reversed = plan(TripRoute.plan(route, customer, true)).routes().getFirst();
        assertThat(reversed.origin()).isEqualTo(route.destination());
        assertThat(reversed.destination()).isEqualTo(route.origin());
        assertThat(jdbc.sql("""
                SELECT planned_geometry->'coordinates'->0 = geometry->'coordinates'-> -1
                FROM trip_route t JOIN saved_route s ON s.id = t.saved_route_id WHERE t.id = ?
                """).param(reversed.id()).query(Boolean.class).single()).isTrue();
    }

    @Test
    void aNewOneGoesToTheEndOfWhatTheVehicleHasOpen() {
        var first = plan(leg());
        assertThat(plan(leg()).id()).isEqualTo(first.id());
        trips.change(first.id(), t -> t.start(now));
        assertThat(plan(leg()).routes()).hasSize(3).last().extracting(TripRoute::status).isEqualTo(RouteStatus.PLANNED);
        trips.change(first.id(), t -> t.end(now));
        assertThat(plan(leg()).id()).isNotEqualTo(first.id());
    }

    @Test
    void aDayHasTheOneThatStartedOnItAlsoWhenTheVehicleLeftTheDayBefore() {
        var id = plan(leg(), leg()).id();
        trips.change(id, t -> t.start(now.minusDays(1)));
        trips.change(id, t -> t.arrive(null, now.minusDays(1)));
        var second = trips.change(id, t -> t.start(now)).routes().getLast();
        assertThat(trips.listBetween("admin-a", null, now.minusHours(1).toInstant(), now.plusHours(1).toInstant()))
                .flatExtracting(Trip::routes).extracting(TripRoute::id).containsExactly(second.id());
    }

    @Test
    void theLineOfALongRoadHasFewerPointsAndItsTwoEnds() {
        jdbc.sql("""
                UPDATE saved_route SET geometry = jsonb_build_object('type', 'LineString', 'coordinates',
                    (SELECT jsonb_agg(jsonb_build_array(n, 0)) FROM generate_series(1, 4000) n))
                """).update();
        var leg = plan(leg()).routes().getFirst().id();
        var points = trips.lines("admin-a", List.of(leg), 500).getFirst().geometry().coordinates();
        assertThat(points).hasSizeBetween(400, 502);
        assertThat(points.getFirst().getFirst()).isEqualTo(1);
        assertThat(points.getLast().getFirst()).isEqualTo(4000);
        assertThat(trips.lines("admin-a", List.of(leg), 5000).getFirst().geometry().coordinates()).hasSize(4000);
        assertThat(trips.lines("admin-b", List.of(leg), 500)).isEmpty();
    }

    @Test
    void replacesPendingRoutesInOrder() {
        var trip = plan(leg(), leg(), leg(), leg());
        var routes = trip.routes();
        var pending = List.of(routes.get(3), routes.get(0), routes.get(2));
        trips.change(trip.id(), t -> t.withPending(pending, now));
        assertThat(trips.get("admin-a", trip.id()).routes()).containsExactlyElementsOf(pending);
        assertThat(jdbc.sql("SELECT position FROM trip_route WHERE trip_id = ? ORDER BY position")
                .param(trip.id()).query(Integer.class).list()).containsExactly(1, 2, 3);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void farArrivalWritesOneNotice(boolean hasCustomer) {
        var id = plan(TripRoute.plan(route, hasCustomer ? customer : null, false)).id();
        trips.change(id, t -> t.start(now));
        trips.change(id, t -> t.arrive(null, now));
        trips.change(id, t -> t.arrive(null, now));
        assertThat(jdbc.sql("""
                SELECT data->'recipients'->>0 FROM outbox_event WHERE type = 'TripArrivedFar' AND data->>'tripId' = ?
                """).param(id.toString()).query(String.class).list()).containsExactly("admin-a@example.invalid");
    }
}
