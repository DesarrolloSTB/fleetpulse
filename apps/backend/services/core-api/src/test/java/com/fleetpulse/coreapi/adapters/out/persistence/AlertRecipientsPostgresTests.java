package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Action;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Change;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.MonitoredVehicle;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-257: who gets the email of an alert and of an SOS. */
@Testcontainers(disabledWithoutDocker = true)
class AlertRecipientsPostgresTests {
    private static final String ADMIN = "admin-a@example.invalid";
    private static final String OWNER = "owner-a@example.invalid";

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private JdbcClient jdbc;
    private VehicleFixtures fixtures;

    @BeforeEach
    void setUp() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        fixtures = VehicleFixtures.seed(jdbc);
        jdbc.sql("TRUNCATE outbox_event").update();
    }

    @ParameterizedTest
    @EnumSource(names = {"OFF_ROUTE", "LOW_BATTERY", "POWER_CUT"})
    void startAndEndGoToTheAdminsAndTheOwner(AlertType type) {
        apply(fixtures.vehicleA1, type, new Change(Action.OPEN, null, Instant.now()));
        apply(fixtures.vehicleA1, type, new Change(Action.CLOSE, null, null));

        assertThat(recipients("AlertOpened")).containsExactlyInAnyOrder(ADMIN, OWNER);
        assertThat(recipients("AlertClosed")).containsExactlyInAnyOrder(ADMIN, OWNER);
    }

    @Test
    void ownerOfAnotherVehicleGetsNothing() {
        apply(fixtures.vehicleA2, AlertType.OFF_ROUTE, new Change(Action.OPEN, null, Instant.now()));

        assertThat(recipients("AlertOpened")).containsExactly(ADMIN);
    }

    @Test
    void otherAlertsStillGoToTheTeam() {
        apply(fixtures.vehicleA1, AlertType.OVER_SPEED, new Change(Action.OPEN, "95 km/h", Instant.now()));

        assertThat(jdbc.sql("SELECT data->>'recipients' IS NULL FROM outbox_event")
                .query(Boolean.class).single()).isTrue();
    }

    @Test
    void sosSentTwiceByARetryWritesOneEvent() {
        UUID clientId = UUID.randomUUID();
        sendSos(fixtures.vehicleA1, clientId);
        sendSos(fixtures.vehicleA1, clientId);

        assertThat(recipients("SosRaised")).containsExactlyInAnyOrder(ADMIN, OWNER);
        assertThat(jdbc.sql("""
                SELECT data->>'plate' || ' ' || (data->'position'->>'lat') FROM outbox_event
                """).query(String.class).single()).isEqualTo("A-001 -0.22");
    }

    @Test
    void sosOfAPersonalAccountWritesNoEvent() {
        jdbc.sql("UPDATE account SET plan = 'PERSONAL' WHERE id = ?").param(fixtures.accountA).update();
        sendSos(fixtures.vehicleA1, null);

        assertThat(jdbc.sql("SELECT COUNT(*) FROM outbox_event").query(Long.class).single()).isZero();
    }

    private void apply(UUID vehicleId, AlertType type, Change change) {
        var vehicle = new MonitoredVehicle(vehicleId, fixtures.accountA, false, false, 70, Set.of(), null);
        new JdbcAlertAdapter(jdbc, event -> { }).apply(vehicle, null,
                new AlertPolicy.Decision(Map.of(type, change), false, false));
    }

    private void sendSos(UUID vehicleId, UUID clientId) {
        Instant now = Instant.now();
        new JdbcSosAdapter(jdbc).saveSos(fixtures.accountA, vehicleId, clientId, -0.22, -78.51, now, now, now);
    }

    private List<String> recipients(String event) {
        return jdbc.sql("SELECT jsonb_array_elements_text(data->'recipients') FROM outbox_event WHERE type = ?")
                .param(event).query(String.class).list();
    }
}
