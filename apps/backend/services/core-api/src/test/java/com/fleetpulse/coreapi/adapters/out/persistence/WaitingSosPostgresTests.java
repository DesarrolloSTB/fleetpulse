package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-287: gps-gateway saves the SOS of a phone, and core-api opens its alert. */
@Testcontainers(disabledWithoutDocker = true)
class WaitingSosPostgresTests {
    private static final Instant SENT_AT = Instant.parse("2026-12-25T20:00:05Z");

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcSosAdapter sos;
    private JdbcSosNoticeAdapter notices;

    @BeforeEach
    void setUp() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        jdbc.sql("TRUNCATE outbox_event").update();
        sos = new JdbcSosAdapter(jdbc);
        notices = new JdbcSosNoticeAdapter(jdbc);
    }

    @Test
    void opensOneAlertWithItsEventAndItsNotice() {
        waitingSos(fixtures.vehicleA1, "{\"lat\":-0.22,\"lon\":-78.51,\"at\":\"2026-12-25T20:00:00Z\"}");

        assertThat(sos.openWaitingSos(10)).isEqualTo(1);
        assertThat(sos.openWaitingSos(10)).isZero();

        SosAlert alert = notices.findUndeliveredOpenSos(10).getFirst();
        assertThat(alert.vehicleId()).isEqualTo(fixtures.vehicleA1);
        assertThat(alert.startedAt()).isEqualTo(SENT_AT);
        assertThat(alert.lat()).isEqualTo(-0.22);
        assertThat(alert.positionAt()).isEqualTo("2026-12-25T20:00:00Z");
        assertThat(jdbc.sql("""
                SELECT data->>'alertId' FROM outbox_event WHERE type = 'SosRaised' AND account_id = ?
                """).param(fixtures.accountA).query(String.class).single()).isEqualTo(alert.id().toString());
    }

    @Test
    void saysThatItComesFromThePanicButton() {
        jdbc.sql("INSERT INTO sos_event (vehicle_id, source) VALUES (?, 'GT06')").param(fixtures.vehicleA1).update();
        waitingSos(fixtures.vehicleB1, null);
        sos.openWaitingSos(10);

        assertThat(alertValue(fixtures.vehicleA1)).isEqualTo("Panic button of the vehicle");
        assertThat(alertValue(fixtures.vehicleB1)).isNull();
    }

    @Test
    void opensEachSosWithItsOwnAlertAndRespectsTheLimit() {
        waitingSos(fixtures.vehicleA1, null);
        waitingSos(fixtures.vehicleB1, null);

        assertThat(sos.openWaitingSos(1)).isEqualTo(1);
        assertThat(sos.openWaitingSos(1)).isEqualTo(1);

        assertThat(notices.findUndeliveredOpenSos(10)).extracting(SosAlert::vehicleId)
                .containsExactlyInAnyOrder(fixtures.vehicleA1, fixtures.vehicleB1);
    }

    @Test
    void doesNotEscalateAnSosThatIsNotOpenYet() {
        waitingSos(fixtures.vehicleA1, null);
        jdbc.sql("UPDATE sos_event SET received_at = NOW() - INTERVAL '6 minutes'").update();

        assertThat(notices.escalateUnattended(10)).isZero();

        sos.openWaitingSos(10);
        assertThat(notices.escalateUnattended(10)).isEqualTo(1);
    }

    private String alertValue(UUID vehicleId) {
        return (String) jdbc.sql("SELECT value FROM alert WHERE type = 'SOS' AND vehicle_id = ?").param(vehicleId)
                .query().singleRow().get("value");
    }

    private void waitingSos(UUID vehicleId, String positionJson) {
        jdbc.sql("""
                INSERT INTO sos_event (vehicle_id, client_id, source, sent_at, position)
                VALUES (:vehicleId, :clientId, 'APP', :sentAt, CAST(:position AS jsonb))
                """).param("vehicleId", vehicleId).param("clientId", UUID.randomUUID())
                .param("sentAt", Timestamp.from(SENT_AT)).param("position", positionJson, Types.VARCHAR).update();
    }
}
