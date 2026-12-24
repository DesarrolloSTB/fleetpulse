package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.*;

import com.fleetpulse.coreapi.application.usecase.ResolvePublicTrackUseCase;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class JdbcTripAdapterPostgresTests {
    @Container static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    private JdbcClient jdbc;
    private JdbcTripAdapter trips;
    private VehicleFixtures f;
    private UUID customer;
    private UUID route;

    @BeforeEach
    void seed() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        f = VehicleFixtures.seed(jdbc);
        trips = new JdbcTripAdapter(jdbc);
        customer = jdbc.sql("INSERT INTO customer (account_id, name) VALUES (?, 'Client') RETURNING id")
                .param(f.accountA).query(UUID.class).single();
        route = jdbc.sql("""
                INSERT INTO saved_route (account_id, name, origin, destination, geometry, calculation_type)
                VALUES (?, 'Route', '{"lat":1,"lon":1}', '{"lat":2,"lon":2}',
                        '{"type":"LineString","coordinates":[[1,1],[2,2]]}', 'STRAIGHT_LINE') RETURNING id
                """).param(f.accountA).query(UUID.class).single();
    }

    private Trip plan(UUID vehicle) {
        return trips.plan(f.accountA, vehicle, customer, route, UUID.randomUUID().toString(), "admin-a");
    }

    @Test
    void rejectsForeignResourcesAndUnassignedDrivers() {
        assertThatThrownBy(() -> plan(f.vehicleB1)).hasMessage("VEHICLE_NOT_FOUND");
        assertThatThrownBy(() -> trips.plan(f.accountB, f.vehicleB1, customer, route, "foreign-customer", "admin-b"))
                .hasMessage("CUSTOMER_NOT_FOUND");
        UUID customerB = jdbc.sql("INSERT INTO customer (account_id, name) VALUES (?, 'B') RETURNING id")
                .param(f.accountB).query(UUID.class).single();
        assertThatThrownBy(() -> trips.plan(f.accountB, f.vehicleB1, customerB, route, "foreign-route", "admin-b"))
                .hasMessage("ROUTE_NOT_FOUND");
        assertThat(jdbc.sql("SELECT count(*) FROM share_link").query(Integer.class).single()).isZero();
        UUID id = plan(f.vehicleA2).id();
        assertThatThrownBy(() -> trips.start("driver-a", id)).hasMessage("TRIP_NOT_FOUND");
        trips.start("admin-a", id);
        assertThatThrownBy(() -> trips.start("admin-a", id)).hasMessage("INVALID_TRIP_STATUS");
    }

    @Test
    void cancelsBeforeStartAndEndsOnlyOldArrivals() {
        Trip cancelled = trips.end("admin-a", plan(f.vehicleA1).id());
        assertThat(cancelled.startedAt()).isNull();
        assertThat(cancelled.endedAt()).isNotNull();

        UUID id = plan(f.vehicleA1).id();
        trips.start("driver-a", id);
        var arrived = trips.arrive("driver-a", id, null, true).arrivedAt();
        trips.endOldArrivals(arrived.minusSeconds(1));
        assertThat(trips.get("admin-a", id).status().name()).isEqualTo("ARRIVED");
        trips.endOldArrivals(arrived);
        assertThat(trips.get("admin-a", id).status().name()).isEqualTo("ENDED");
    }

    @Test
    void simultaneousStartsHaveOneWinner() throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(startTogether(plan(f.vehicleA1).id(), barrier));
            var second = executor.submit(startTogether(plan(f.vehicleA1).id(), barrier));
            assertThat(java.util.List.of(first.get(), second.get())).containsExactlyInAnyOrder("ACTIVE", "VEHICLE_HAS_ACTIVE_TRIP");
        }
    }

    private Callable<String> startTogether(UUID id, CyclicBarrier barrier) {
        return () -> {
            barrier.await(10, java.util.concurrent.TimeUnit.SECONDS);
            try {
                return trips.start("driver-a", id).status().name();
            } catch (TripRejected rejection) {
                return rejection.getMessage();
            }
        };
    }

    @Test
    void linkFollowsTripAndFarArrivalWritesOneNotice() {
        var id = plan(f.vehicleA1).id();
        String token = trips.link("admin-a", id).token();
        var reads = new java.util.concurrent.atomic.AtomicInteger();
        var publicTrack = new ResolvePublicTrackUseCase(new JdbcShareLinkAdapter(jdbc), (vehicle, now) -> {
            reads.incrementAndGet();
            return Optional.empty();
        }, Clock.systemUTC());
        assertThat(publicTrack.execute(token).link().tripStatus()).isEqualTo("PLANNED");
        assertThatThrownBy(() -> publicTrack.route(token)).isInstanceOf(ResolvePublicTrackUseCase.LinkNotFoundException.class);
        trips.start("driver-a", id);
        assertThat(publicTrack.route(token)).contains("LineString");
        publicTrack.execute(token);
        trips.arrive("driver-a", id, null, true);
        assertThat(publicTrack.execute(token).link().arrivedAt()).isNotNull();
        assertThatThrownBy(() -> publicTrack.route(token)).isInstanceOf(ResolvePublicTrackUseCase.LinkNotFoundException.class);
        assertThat(jdbc.sql("""
                SELECT data->'recipients'->>0 FROM outbox_event WHERE type = 'TripArrivedFar' AND data->>'tripId' = ?
                """).param(id.toString()).query(String.class).list()).containsExactly("admin-a@example.invalid");
        trips.end("admin-a", id);
        assertThatThrownBy(() -> publicTrack.execute(token)).isInstanceOf(ResolvePublicTrackUseCase.LinkGoneException.class);
        assertThatThrownBy(() -> publicTrack.route(token)).isInstanceOf(ResolvePublicTrackUseCase.LinkGoneException.class);
        assertThat(reads.get()).isOne();
    }
}
