package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.PhoneAlert;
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

/** FTW-120 and FTW-354: which phones ring, and when. A-001 is of owner-a, A-002 has no owner, see {@link VehicleFixtures}. */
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
        PhoneAlert attended = phones.findPending(10).getFirst();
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

        UUID moved = open(fixtures.vehicleA2, "MOVED");
        assertThat(phones.findPending(10)).singleElement().satisfies(alert -> {
            assertThat(alert.alertId()).isEqualTo(moved);
            assertThat(alert.phones()).containsExactly("phone-admin-a");
        });
    }

    /** FTW-354: the SOS goes first, and the others only say if the vehicle has Watch on. */
    @Test
    void somebodyCanBeTakingTheVehicle() {
        open(fixtures.vehicleA2, "POWER_CUT");
        for (String type : new String[] {"ENGINE_ON", "MOVED"}) open(fixtures.vehicleA1, type);
        for (String type : new String[] {"NO_SIGNAL", "LOW_BATTERY", "OVER_SPEED", "ZONE_LEFT"}) open(fixtures.vehicleA1, type);
        openSos(fixtures.vehicleA1);
        jdbc.sql("UPDATE vehicle SET watch = TRUE, watch_since = NOW() WHERE id = ?").param(fixtures.vehicleA1).update();

        assertThat(phones.findPending(10)).extracting(PhoneAlert::type, PhoneAlert::watched).containsExactly(
                tuple(AlertType.SOS, true), tuple(AlertType.POWER_CUT, false), tuple(AlertType.ENGINE_ON, true),
                tuple(AlertType.MOVED, true));
    }

    /** The phone of the driver had no internet: the SOS started long ago, and the server has it since now. */
    @Test
    void anSosThatArrivesLateRings() {
        openSos(fixtures.vehicleA1);
        open(fixtures.vehicleA1, "MOVED");
        jdbc.sql("UPDATE alert SET started_at = NOW() - INTERVAL '2 hours'").update();

        assertThat(phones.findPending(10)).extracting(PhoneAlert::type).containsExactly(AlertType.SOS);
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
        var schema = FleetPulseContainers.schemaSql();
        jdbc.sql("DROP TABLE sos_phone").update();
        jdbc.sql("ALTER TABLE alert DROP COLUMN phones_rang_at, DROP COLUMN phones_cleared_at").update();
        jdbc.sql("ALTER TABLE sos_event ADD COLUMN phones_rang_at TIMESTAMPTZ, ADD COLUMN phones_cleared_at TIMESTAMPTZ").update();

        for (int time = 0; time < 2; time++) {
            for (String file : new String[] {"upgrade-ftw-120.sql", "upgrade-ftw-354.sql"}) {
                jdbc.sql(Files.readString(schema.resolveSibling(file))).update();
            }
        }

        phones.register("admin-a", "phone-admin-a");
        openSos(fixtures.vehicleA1);
        assertThat(phones.findPending(10)).hasSize(1);
    }

    private UUID openSos(UUID vehicle) {
        UUID alert = open(vehicle, "SOS");
        jdbc.sql("INSERT INTO sos_event (alert_id, vehicle_id, source) VALUES (?, ?, 'APP')").params(alert, vehicle).update();
        return alert;
    }

    private UUID open(UUID vehicle, String type) {
        UUID alert = UUID.randomUUID();
        jdbc.sql("INSERT INTO alert (id, vehicle_id, type) VALUES (?, ?, ?)").params(alert, vehicle, type).update();
        return alert;
    }

    private void close(UUID alert) {
        jdbc.sql("UPDATE alert SET closed_at = NOW() WHERE id = ?").param(alert).update();
    }
}
