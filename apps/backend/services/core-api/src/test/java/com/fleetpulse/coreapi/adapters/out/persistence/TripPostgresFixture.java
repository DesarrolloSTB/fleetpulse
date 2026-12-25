package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.trip.Customer;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
abstract class TripPostgresFixture {
    @Container static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    JdbcClient jdbc;
    JdbcTripAdapter trips;
    VehicleFixtures f;
    Customer customer;
    SavedRoute route;
    OffsetDateTime now = OffsetDateTime.now().withNano(0);
    DriverManagerDataSource source;

    @BeforeEach
    void seed() {
        source = new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = JdbcClient.create(source);
        f = VehicleFixtures.seed(jdbc);
        trips = new JdbcTripAdapter(jdbc, "https://fleet.test");
        UUID customerId = jdbc.sql("INSERT INTO customer (account_id, name) VALUES (?, 'Client') RETURNING id")
                .param(f.accountA).query(UUID.class).single();
        UUID routeId = jdbc.sql("""
                INSERT INTO saved_route (account_id, name, origin, destination, geometry, calculation_type)
                VALUES (?, 'Route', '{"lat":1,"lon":1}', '{"lat":2,"lon":2}',
                        '{"type":"LineString","coordinates":[[1,1],[2,2]]}', 'STRAIGHT_LINE') RETURNING id
                """).param(f.accountA).query(UUID.class).single();
        customer = new JdbcCustomerAdapter(jdbc).findById(f.accountA, customerId).orElseThrow();
        route = new JdbcSavedRouteAdapter(jdbc).findById(f.accountA, routeId).orElseThrow();
    }

    Trip plan(TripRoute... routes) {
        return trips.plan(f.accountA, f.vehicleA1, List.of(routes));
    }

    TripRoute leg() {
        return TripRoute.plan(route, customer, false);
    }
}
