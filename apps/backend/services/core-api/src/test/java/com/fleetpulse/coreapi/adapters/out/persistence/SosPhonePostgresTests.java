package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.sos.SosCall;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-120: which phones ring, and when. A-001 is of owner-a, A-002 has no owner, see {@link VehicleFixtures}. */
@Testcontainers(disabledWithoutDocker = true)
class SosPhonePostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcSosPhoneAdapter phones;

    @BeforeEach
    void eachUserHasAPhone() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        phones = new JdbcSosPhoneAdapter(jdbc);
        for (String user : new String[] {"admin-a", "owner-a", "driver-a", "admin-b"}) phones.register(user, "phone-" + user);
    }

    @Test
    void theAdminsAndTheOwnerOfThatVehicle() {
        UUID ofTheOwner = openSos(fixtures.vehicleA1);
        UUID ofNobody = openSos(fixtures.vehicleA2);

        assertThat(phones.findPending(10)).satisfiesExactlyInAnyOrder(
                call -> {
                    assertThat(call.alertId()).isEqualTo(ofTheOwner);
                    assertThat(call.vehicleId()).isEqualTo(fixtures.vehicleA1);
                    assertThat(call.plate()).isEqualTo("A-001");
                    assertThat(call.open()).isTrue();
                    assertThat(call.phones()).containsExactlyInAnyOrder("phone-admin-a", "phone-owner-a");
                },
                call -> {
                    assertThat(call.alertId()).isEqualTo(ofNobody);
                    assertThat(call.phones()).containsExactly("phone-admin-a");
                });
    }

    @Test
    void ringsOnceAndClearsOnceWhenItIsAttended() {
        UUID alert = openSos(fixtures.vehicleA1);
        phones.markSent(phones.findPending(10).getFirst());
        assertThat(phones.findPending(10)).isEmpty();

        close(alert);
        SosCall attended = phones.findPending(10).getFirst();
        assertThat(attended.open()).isFalse();
        phones.markSent(attended);
        assertThat(phones.findPending(10)).isEmpty();
    }

    @Test
    void anSosAttendedBeforeItRangSaysNothing() {
        close(openSos(fixtures.vehicleA1));

        assertThat(phones.findPending(10)).isEmpty();
    }

    @Test
    void anOldSosDoesNotRing() {
        openSos(fixtures.vehicleA1);
        jdbc.sql("UPDATE sos_event SET received_at = NOW() - INTERVAL '11 minutes'").update();

        assertThat(phones.findPending(10)).isEmpty();
    }

    @Test
    void aPersonalAccountDoesNotRing() {
        openSos(fixtures.vehicleA1);
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();

        assertThat(phones.findPending(10)).isEmpty();
    }

    @Test
    void aPhoneChangesHandsAndIsForgotten() {
        phones.register("admin-b", "phone-admin-a");
        openSos(fixtures.vehicleA2);
        assertThat(phones.findPending(10).getFirst().phones()).isEmpty();

        phones.forget("phone-admin-a");
        assertThat(jdbc.sql("SELECT COUNT(*) FROM sos_phone").query(Integer.class).single()).isEqualTo(3);
    }

    @Test
    void theUpgradeRunsTwice() throws IOException {
        String upgrade = Files.readString(FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-120.sql"));
        jdbc.sql("DROP TABLE sos_phone").update();
        jdbc.sql("ALTER TABLE sos_event DROP COLUMN phones_rang_at, DROP COLUMN phones_cleared_at").update();

        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update();

        phones.register("admin-a", "phone-admin-a");
        openSos(fixtures.vehicleA1);
        assertThat(phones.findPending(10)).hasSize(1);
    }

    private UUID openSos(UUID vehicle) {
        UUID alert = UUID.randomUUID();
        jdbc.sql("INSERT INTO alert (id, vehicle_id, type) VALUES (?, ?, 'SOS')").params(alert, vehicle).update();
        jdbc.sql("INSERT INTO sos_event (alert_id, vehicle_id, source) VALUES (?, ?, 'APP')").params(alert, vehicle).update();
        return alert;
    }

    private void close(UUID alert) {
        jdbc.sql("UPDATE alert SET closed_at = NOW() WHERE id = ?").param(alert).update();
    }
}
