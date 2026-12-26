package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

public class JdbcShareLinkAdapterTests {
    public static final Instant EXPIRES = Instant.parse("2026-12-10T18:00:00Z");
    public static final UUID VEHICLE = UUID.randomUUID();

    private EmbeddedDatabase database;
    private JdbcShareLinkAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        JdbcClient jdbc = JdbcClient.create(database);
        seedLinks(jdbc);
        adapter = new JdbcShareLinkAdapter(jdbc);
    }

    /**
     * Tables and rows used by this test and by the controller test. Tokens: "vehicle-link" (valid),
     * "trip-link" (revoked, trip ENDED), "ended-trip-link" (trip ENDED) and "expired-link" (expired an hour earlier).
     */
    public static void seedLinks(JdbcClient jdbc) {
        jdbc.sql("CREATE TABLE IF NOT EXISTS vehicle (id UUID, account_id INT, plate VARCHAR, type VARCHAR, model VARCHAR,"
                + " driver_id UUID, owner_id UUID)").update();
        jdbc.sql("CREATE TABLE trip (id UUID, vehicle_id UUID, status VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE trip_route (id UUID, trip_id UUID, customer_id UUID, position INT, status VARCHAR,
                                         planned_geometry VARCHAR, started_at TIMESTAMP WITH TIME ZONE,
                                         arrived_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                CREATE TABLE share_link (id UUID, token VARCHAR, kind VARCHAR, trip_id UUID, vehicle_id UUID,
                                         created_by UUID, expires_at TIMESTAMP WITH TIME ZONE, revoked BOOLEAN, customer_id UUID)
                """).update();

        UUID trip = UUID.randomUUID();
        OffsetDateTime expires = OffsetDateTime.ofInstant(EXPIRES, ZoneOffset.UTC);
        jdbc.sql("INSERT INTO vehicle (id, account_id, plate, type) VALUES (?, 1, 'T-100', 'TRUCK')").param(VEHICLE).update();
        jdbc.sql("INSERT INTO trip (id, vehicle_id, status) VALUES (?, ?, 'ENDED')").params(trip, VEHICLE).update();
        jdbc.sql("INSERT INTO share_link VALUES (?, 'vehicle-link', 'VEHICLE', NULL, ?, NULL, ?, FALSE, NULL)")
                .params(UUID.randomUUID(), VEHICLE, expires).update();
        jdbc.sql("INSERT INTO share_link VALUES (?, 'trip-link', 'TRIP', ?, NULL, NULL, ?, TRUE, NULL)")
                .params(UUID.randomUUID(), trip, expires).update();
        jdbc.sql("INSERT INTO share_link VALUES (?, 'ended-trip-link', 'TRIP', ?, NULL, NULL, ?, FALSE, NULL)")
                .params(UUID.randomUUID(), trip, expires).update();
        jdbc.sql("INSERT INTO share_link VALUES (?, 'expired-link', 'VEHICLE', NULL, ?, NULL, ?, FALSE, NULL)")
                .params(UUID.randomUUID(), VEHICLE, expires.minusHours(1)).update();
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void vehicleLinkShowsItsOwnVehicle() {
        assertThat(adapter.findByToken("vehicle-link")).contains(
                new ShareLink("VEHICLE", VEHICLE, "T-100", VehicleType.TRUCK, null, EXPIRES, false));
    }

    @Test
    void tripLinkShowsTheTripVehicleAndStatus() {
        assertThat(adapter.findByToken("trip-link")).contains(
                new ShareLink("TRIP", VEHICLE, "T-100", VehicleType.TRUCK, "ENDED", EXPIRES, true));
    }

    @Test
    void unknownTokenIsEmpty() {
        assertThat(adapter.findByToken("nope")).isEmpty();
    }

    @Test
    void savesListsActiveAndRevokesVehicleLinks() {
        Instant now = EXPIRES.minusSeconds(60);
        Instant future = EXPIRES.plusSeconds(3600);
        var saved = adapter.save(VEHICLE, "new-token", future, null);

        assertThat(saved.token()).isEqualTo("new-token");
        assertThat(saved.kind()).isEqualTo("VEHICLE");
        assertThat(saved.vehicleId()).isEqualTo(VEHICLE);
        assertThat(saved.revoked()).isFalse();

        assertThat(adapter.listActiveByVehicle(VEHICLE, now))
                .extracting(com.fleetpulse.coreapi.domain.tracking.VehicleShareLink::token)
                .containsExactly("new-token", "vehicle-link");

        assertThat(adapter.revoke(VEHICLE, saved.id())).isTrue();
        assertThat(adapter.revoke(VEHICLE, saved.id())).isFalse();
        assertThat(adapter.findByToken("new-token")).get()
                .extracting(ShareLink::revoked).isEqualTo(true);
        assertThat(adapter.listActiveByVehicle(VEHICLE, now))
                .extracting(com.fleetpulse.coreapi.domain.tracking.VehicleShareLink::token)
                .containsExactly("vehicle-link");
    }
}
