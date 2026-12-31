package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-74: unattended SOS escalation writes one outbox event in the same statement. */
@Testcontainers(disabledWithoutDocker = true)
class SosEscalationPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcSosNoticeAdapter adapter;

    @BeforeEach
    void setUp() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        jdbc.sql("TRUNCATE outbox_event").update();
        adapter = new JdbcSosNoticeAdapter(jdbc);
    }

    @Test
    void escalatesOnceWithAdminsOwnerAndEventData() {
        addAdmin(fixtures.accountA, "admin2-a");
        UUID alertId = insertSos(fixtures.vehicleA1, "6 minutes",
                "{\"lat\":-0.22,\"lon\":-78.51,\"at\":\"2026-12-21T18:00:00Z\"}", false);

        assertThat(adapter.escalateUnattended(10)).isEqualTo(1);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM sos_event WHERE alert_id = ? AND escalated")
                .param(alertId).query(Long.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM outbox_event
                WHERE type = 'SosEscalated' AND account_id = ?
                  AND data->>'alertId' = ? AND data->>'vehicleId' = ?
                  AND data->>'plate' = 'A-001'
                  AND data->>'raisedAt' IS NOT NULL
                  AND (data->'position'->>'lat')::double precision = -0.22
                  AND (data->'position'->>'lon')::double precision = -78.51
                """).params(fixtures.accountA, alertId.toString(), fixtures.vehicleA1.toString())
                .query(Long.class).single()).isEqualTo(1);
        assertThat(recipients()).containsExactlyInAnyOrder(
                "admin-a@example.invalid", "admin2-a@example.invalid", "owner-a@example.invalid");

        assertThat(adapter.escalateUnattended(10)).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event").query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void skipsBeforeFiveMinutesAttendedPersonalAndOlderThan24Hours() {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountB).update();
        insertSos(fixtures.vehicleA1, "4 minutes", "{\"lat\":0,\"lon\":0}", false);
        insertSos(fixtures.vehicleA2, "6 minutes", "{\"lat\":0,\"lon\":0}", true);
        insertSos(fixtures.vehicleA2, "25 hours", "{\"lat\":0,\"lon\":0}", false);
        insertSos(fixtures.vehicleB1, "6 minutes", "{\"lat\":0,\"lon\":0}", false);

        assertThat(adapter.escalateUnattended(10)).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM sos_event WHERE escalated").query(Long.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event").query(Long.class).single()).isZero();
    }

    @Test
    void escalatesBusinessPlanWithoutPositionAndOnlyItsAdmins() {
        jdbc.sql("UPDATE account SET plan = 'BUSINESS' WHERE id = ?").param(fixtures.accountB).update();
        insertSos(fixtures.vehicleB1, "6 minutes", null, false);

        assertThat(adapter.escalateUnattended(10)).isEqualTo(1);

        assertThat(recipients()).containsExactly("admin-b@example.invalid");
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM outbox_event
                WHERE account_id = ? AND data->>'position' IS NULL
                """).param(fixtures.accountB).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void keepsTheFirstTimeTheContactWasNotified() {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();
        jdbc.sql("""
                INSERT INTO emergency_contact (account_id, name, phone, email)
                VALUES (?, 'Ana', '+593991112222', 'ana@example.org')
                """).param(fixtures.accountA).update();
        UUID alertId = insertSos(fixtures.vehicleA1, "1 minute", null, false);
        Instant first = Instant.parse("2026-12-21T18:00:00Z");

        assertThat(adapter.notifyEmergencyContact(alertId, "tok-1", fixtures.adminA, first)).isTrue();
        assertThat(adapter.notifyEmergencyContact(alertId, "tok-2", fixtures.adminA, first.plusSeconds(60))).isFalse();

        assertThat(jdbc.sql("SELECT contact_notified_at FROM sos_event WHERE alert_id = ?")
                .param(alertId).query(Timestamp.class).single().toInstant()).isEqualTo(first);
    }

    private void addAdmin(UUID accountId, String subject) {
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email)
                VALUES (?, ?, ?, 'ACCOUNT_ADMIN', ?, ?)
                """).params(UUID.randomUUID(), accountId, subject, subject, subject + "@example.invalid").update();
    }

    private UUID insertSos(UUID vehicleId, String ago, String positionJson, boolean attended) {
        UUID alertId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO alert (id, vehicle_id, type, started_at)
                VALUES (:alertId, :vehicleId, 'SOS', NOW() - CAST(:ago AS INTERVAL))
                """).param("alertId", alertId).param("vehicleId", vehicleId).param("ago", ago).update();
        jdbc.sql("""
                INSERT INTO sos_event (alert_id, vehicle_id, source, raised_at, received_at, position, attended_at)
                VALUES (:alertId, :vehicleId, 'APP', NOW() - CAST(:ago AS INTERVAL), NOW() - CAST(:ago AS INTERVAL),
                        CAST(:position AS jsonb), CASE WHEN :attended THEN NOW() END)
                """).param("alertId", alertId).param("vehicleId", vehicleId).param("ago", ago)
                .param("position", positionJson, Types.VARCHAR).param("attended", attended).update();
        return alertId;
    }

    private List<String> recipients() {
        return jdbc.sql("""
                SELECT jsonb_array_elements_text(data->'recipients')
                FROM outbox_event WHERE type = 'SosEscalated'
                """).query(String.class).list();
    }
}
