package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.nio.file.Files;
import java.sql.DriverManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class TripUpgradePostgresTests {
    @Container static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void repeatedUpgradePreservesLegacyTripsAndLinks() throws Exception {
        try (var connection = DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
            var jdbc = JdbcClient.create(new SingleConnectionDataSource(connection, true));
            jdbc.sql("CREATE SCHEMA legacy").update();
            jdbc.sql("SET search_path TO legacy").update();
            jdbc.sql("""
                    CREATE TABLE vehicle (id uuid PRIMARY KEY, account_id uuid);
                    CREATE TABLE customer (id uuid PRIMARY KEY);
                    CREATE TABLE saved_route (id uuid PRIMARY KEY, account_id uuid, geometry jsonb);
                    CREATE TABLE trip (id uuid PRIMARY KEY, vehicle_id uuid, customer_id uuid, origin jsonb,
                        destination jsonb, planned_geometry jsonb, status text, created_at timestamptz, started_at timestamptz,
                        near_destination_since timestamptz, arrived_position jsonb, arrived_far boolean,
                        arrived_at timestamptz, ended_at timestamptz);
                    CREATE TABLE share_link (token text PRIMARY KEY, kind text, trip_id uuid);
                    """).update();
            var customer = UUID.randomUUID();
            var vehicle = UUID.randomUUID();
            var account = UUID.randomUUID();
            var saved = UUID.randomUUID();
            jdbc.sql("INSERT INTO customer VALUES (?)").param(customer).update();
            jdbc.sql("INSERT INTO vehicle VALUES (?, ?)").params(vehicle, account).update();
            jdbc.sql("INSERT INTO saved_route VALUES (?, ?, '{}'), (?, ?, '{\"coordinates\":[[1,1],[2,2]]}')")
                    .params(UUID.randomUUID(), account, saved, account).update();
            var statuses = List.of("PLANNED", "ACTIVE", "ARRIVED", "ENDED", "ENDED");
            for (int i = 0; i < statuses.size(); i++) {
                var id = UUID.randomUUID();
                jdbc.sql("""
                        INSERT INTO trip (id, vehicle_id, customer_id, origin, destination, planned_geometry, status,
                                          created_at, started_at, arrived_at, ended_at, arrived_far)
                        VALUES (?, ?, ?, '{}', '{}', '{"coordinates":[[1,1],[2,2]]}', ?, now(),
                                CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END, CASE WHEN ? THEN now() END, false)
                        """).params(id, vehicle, customer, statuses.get(i), i > 0, i == 2 || i == 4, i >= 3).update();
                jdbc.sql("INSERT INTO share_link VALUES (?, 'TRIP', ?)").params("token" + i, id).update();
            }
            for (int version : List.of(242, 199, 242)) {
                var file = FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-" + version + ".sql");
                try (var statement = connection.createStatement()) {
                    statement.execute(Files.readString(file));
                }
            }
            assertThat(jdbc.sql("""
                    SELECT r.status FROM trip_route r JOIN share_link l ON l.trip_id = r.trip_id
                    WHERE r.position = 1 AND r.customer_id = ? AND l.customer_id = ? AND r.saved_route_id = ?
                    ORDER BY l.token
                    """).params(customer, customer, saved).query(String.class).list())
                    .containsExactly("PLANNED", "ACTIVE", "ARRIVED", "CANCELED", "ARRIVED");
            assertThat(jdbc.sql("SELECT count(*) FROM trip_route").query(Integer.class).single()).isEqualTo(5);
            assertThat(jdbc.sql("""
                    SELECT column_name FROM information_schema.columns WHERE table_schema = 'legacy' AND table_name = 'trip'
                    """).query(String.class).list()).containsExactlyInAnyOrder("id", "vehicle_id", "status", "created_at",
                            "started_at", "arrived_at", "ended_at");
        }
    }
}
