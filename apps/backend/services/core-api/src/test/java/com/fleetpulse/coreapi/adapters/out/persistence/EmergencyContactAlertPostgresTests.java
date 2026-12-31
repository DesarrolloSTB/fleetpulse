package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.usecase.SendSosUseCase;
import com.fleetpulse.coreapi.domain.sos.SendSosCommand;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-186: Personal SOS emergency contact notification, atomicity, concurrency, and GT06 panic button. */
@Testcontainers(disabledWithoutDocker = true)
class EmergencyContactAlertPostgresTests {
    private static final Instant NOW = Instant.now().truncatedTo(ChronoUnit.MILLIS);

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;
    private JdbcSosAdapter sosRepo;
    private JdbcSosNoticeAdapter notices;
    private LiveStatePort liveState;
    private AlertPublisherPort alertPublisher;
    private SendSosUseCase useCase;

    @BeforeEach
    void setUp() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        jdbc.sql("TRUNCATE outbox_event").update();
        sosRepo = new JdbcSosAdapter(jdbc);
        notices = new JdbcSosNoticeAdapter(jdbc, "https://fleet.test");
        liveState = mock();
        alertPublisher = mock();
        useCase = new SendSosUseCase(sosRepo, notices, liveState, alertPublisher, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void personalWithContactWritesOneEventAnd24hShareLinkWithAndWithoutPosition() {
        makePersonalWithContact(fixtures.accountA, "ana@example.org");

        useCase.send("admin-a", fixtures.vehicleA2, new SendSosCommand(null, -0.22, -78.51, NOW));

        String token = jdbc.sql("SELECT token FROM share_link WHERE vehicle_id = ?")
                .param(fixtures.vehicleA2).query(String.class).single();
        assertThat(jdbc.sql("SELECT expires_at FROM share_link WHERE token = ?")
                .param(token).query(Timestamp.class).single().toInstant()).isEqualTo(NOW.plus(Duration.ofHours(24)));
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE type = 'SosRaised'")
                .query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM outbox_event
                WHERE type = 'EmergencyContactAlerted'
                  AND account_id = ?
                  AND data->>'plate' = 'A-002'
                  AND data->>'raisedAt' IS NOT NULL
                  AND (data->'position'->>'lat')::double precision = -0.22
                  AND (data->'position'->>'lon')::double precision = -78.51
                  AND data->>'url' = ?
                  AND data->'recipients' = '["ana@example.org"]'::jsonb
                """).params(fixtures.accountA, "https://fleet.test/track/" + token)
                .query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT contact_notified_at FROM sos_event WHERE vehicle_id = ?")
                .param(fixtures.vehicleA2).query(Timestamp.class).single().toInstant()).isEqualTo(NOW);

        // Without position: position is JSON null
        jdbc.sql("TRUNCATE outbox_event").update();
        useCase.send("admin-a", fixtures.vehicleA1, new SendSosCommand(null, null, null, null));
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM outbox_event
                WHERE type = 'EmergencyContactAlerted' AND data->>'plate' = 'A-001' AND data->>'position' IS NULL
                """).query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void sameSosSentTwiceGivesOneEvent() {
        makePersonalWithContact(fixtures.accountA, "ana@example.org");
        UUID clientId = UUID.randomUUID();
        SendSosCommand command = new SendSosCommand(clientId, -0.22, -78.51, NOW);

        assertThat(useCase.send("admin-a", fixtures.vehicleA2, command).created()).isTrue();
        assertThat(useCase.send("admin-a", fixtures.vehicleA2, command).created()).isFalse();

        assertThat(count("share_link")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(1);
    }

    @Test
    void twoRequestsAtTheSameTimeGiveOneEvent() throws Exception {
        makePersonalWithContact(fixtures.accountA, "ana@example.org");
        UUID clientId = UUID.randomUUID();
        SendSosCommand command = new SendSosCommand(clientId, -0.22, -78.51, NOW);

        var start = new CyclicBarrier(2);
        Callable<SendSosUseCase.Result> request = () -> {
            start.await(5, TimeUnit.SECONDS);
            return useCase.send("admin-a", fixtures.vehicleA2, command);
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var task : pool.invokeAll(List.of(request, request), 10, TimeUnit.SECONDS)) {
                task.get();
            }
        }

        assertThat(count("alert")).isEqualTo(1);
        assertThat(count("share_link")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(1);
    }

    @Test
    void personalWithoutContactGivesNoneAndSavesSos() {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();

        var result = useCase.send("admin-a", fixtures.vehicleA2, new SendSosCommand(null, -0.22, -78.51, NOW));

        assertThat(result.created()).isTrue();
        assertThat(count("alert")).isEqualTo(1);
        assertThat(jdbc.sql("SELECT contact_notified_at IS NULL FROM sos_event WHERE alert_id = ?")
                .param(result.alert().id()).query(Boolean.class).single()).isTrue();
        assertThat(count("share_link")).isZero();
        assertThat(count("outbox_event")).isZero();
    }

    @Test
    void fleetAndBusinessGiveNone() {
        // Fleet account (even if a contact row existed)
        insertContact(fixtures.accountA, "fleet@example.org");
        var fleetSos = useCase.send("driver-a", fixtures.vehicleA1, new SendSosCommand(null, -0.22, -78.51, NOW));
        assertThat(notices.notifyEmergencyContact(fleetSos.alert().id(), "tok-fleet", fixtures.driverA, NOW)).isFalse();

        // Business account with a vehicle owner sending SOS
        jdbc.sql("UPDATE account SET plan = 'BUSINESS' WHERE id = ?").param(fixtures.accountB).update();
        jdbc.sql("UPDATE vehicle SET driver_id = ? WHERE id = ?").params(fixtures.adminB, fixtures.vehicleB1).update();
        insertContact(fixtures.accountB, "biz@example.org");
        var bizSos = sosRepo.saveSos(fixtures.accountB, fixtures.vehicleB1, null, -0.22, -78.51, NOW, NOW, NOW);
        assertThat(notices.notifyEmergencyContact(bizSos.alert().id(), "tok-biz", fixtures.adminB, NOW)).isFalse();

        assertThat(count("share_link")).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE type = 'EmergencyContactAlerted'")
                .query(Integer.class).single()).isZero();
    }

    @Test
    void failureWritingEventLeavesSosSavedAndNoShareLink() {
        makePersonalWithContact(fixtures.accountA, "ana@example.org");
        jdbc.sql("ALTER TABLE outbox_event ADD CONSTRAINT no_emergency_alert CHECK (type <> 'EmergencyContactAlerted')")
                .update();

        var result = useCase.send("admin-a", fixtures.vehicleA2, new SendSosCommand(null, -0.22, -78.51, NOW));
        assertThat(result.created()).isTrue();
        assertThat(count("alert")).isEqualTo(1);
        assertThat(jdbc.sql("SELECT contact_notified_at IS NULL FROM sos_event WHERE alert_id = ?")
                .param(result.alert().id()).query(Boolean.class).single()).isTrue();
        assertThat(count("share_link")).isZero();
        assertThat(count("outbox_event")).isZero();

        assertThatThrownBy(() -> notices.notifyEmergencyContact(result.alert().id(), "tok-fail", fixtures.adminA, NOW))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(count("share_link")).isZero();
        assertThat(jdbc.sql("SELECT contact_notified_at IS NULL FROM sos_event WHERE alert_id = ?")
                .param(result.alert().id()).query(Boolean.class).single()).isTrue();

        // Once the database recovers, the pending job notifies the contact once
        jdbc.sql("ALTER TABLE outbox_event DROP CONSTRAINT no_emergency_alert").update();
        useCase.publishPendingAlerts(50);
        assertThat(count("share_link")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(1);
    }

    @Test
    void panicButtonOnPersonalAccountNotifiesContactViaPublishPendingAlerts() {
        makePersonalWithContact(fixtures.accountA, "ana@example.org");
        jdbc.sql("""
                INSERT INTO sos_event (vehicle_id, source, sent_at, position)
                VALUES (?, 'GT06', ?, '{"lat":-0.22,"lon":-78.51,"at":"2026-12-21T18:00:00Z"}'::jsonb)
                """).params(fixtures.vehicleA2, Timestamp.from(NOW)).update();

        int published = useCase.publishPendingAlerts(50);

        assertThat(published).isEqualTo(1);
        verify(alertPublisher).publishSos(any());
        assertThat(jdbc.sql("SELECT value FROM alert WHERE vehicle_id = ? AND type = 'SOS'")
                .param(fixtures.vehicleA2).query(String.class).single()).isEqualTo("Panic button of the vehicle");
        assertThat(count("share_link")).isEqualTo(1);
        assertThat(jdbc.sql("""
                SELECT COUNT(*) FROM outbox_event
                WHERE type = 'EmergencyContactAlerted' AND account_id = ?
                  AND data->>'plate' = 'A-002'
                  AND data->'recipients' = '["ana@example.org"]'::jsonb
                """).param(fixtures.accountA).query(Integer.class).single()).isEqualTo(1);

        // Running again does not duplicate the link or outbox event
        assertThat(useCase.publishPendingAlerts(50)).isZero();
        assertThat(count("share_link")).isEqualTo(1);
        assertThat(count("outbox_event")).isEqualTo(1);
    }

    @Test
    void skipsPersonalSosOlderThan24HoursAndNotifiesOneFrom1HourAgo() {
        makePersonalWithContact(fixtures.accountA, "ana@example.org");
        UUID oldAlert = insertOpenSosAgo(fixtures.vehicleA1, "25 hours");
        UUID recentAlert = insertOpenSosAgo(fixtures.vehicleA2, "1 hour");

        useCase.publishPendingAlerts(50);

        assertThat(jdbc.sql("SELECT contact_notified_at IS NULL FROM sos_event WHERE alert_id = ?")
                .param(oldAlert).query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("SELECT contact_notified_at IS NOT NULL FROM sos_event WHERE alert_id = ?")
                .param(recentAlert).query(Boolean.class).single()).isTrue();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM share_link WHERE vehicle_id = ?")
                .param(fixtures.vehicleA1).query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM share_link WHERE vehicle_id = ?")
                .param(fixtures.vehicleA2).query(Integer.class).single()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE type = 'EmergencyContactAlerted' AND data->>'plate' = 'A-001'")
                .query(Integer.class).single()).isZero();
        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event WHERE type = 'EmergencyContactAlerted' AND data->>'plate' = 'A-002'")
                .query(Integer.class).single()).isEqualTo(1);
    }

    private UUID insertOpenSosAgo(UUID vehicleId, String ago) {
        UUID alertId = UUID.randomUUID();
        jdbc.sql("INSERT INTO alert (id, vehicle_id, type, started_at) VALUES (?, ?, 'SOS', NOW() - CAST(? AS INTERVAL))")
                .params(alertId, vehicleId, ago).update();
        jdbc.sql("""
                INSERT INTO sos_event (alert_id, vehicle_id, source, raised_at, sent_at, received_at, published_at)
                VALUES (?, ?, 'APP', NOW() - CAST(? AS INTERVAL), NOW() - CAST(? AS INTERVAL), NOW() - CAST(? AS INTERVAL), NOW())
                """).params(alertId, vehicleId, ago, ago, ago).update();
        return alertId;
    }

    private void makePersonalWithContact(UUID accountId, String email) {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(accountId).update();
        insertContact(accountId, email);
    }

    private void insertContact(UUID accountId, String email) {
        jdbc.sql("INSERT INTO emergency_contact (account_id, name, phone, email) VALUES (?, 'Ana', '+593991112222', ?)")
                .params(accountId, email).update();
    }

    private int count(String table) {
        return jdbc.sql("SELECT COUNT(*) FROM " + table).query(Integer.class).single();
    }
}
