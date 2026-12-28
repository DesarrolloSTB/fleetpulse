package com.fleetpulse.gpsgateway.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

/** One SOS for each call for help of the panic button, with the real schema (FTW-278). */
@Testcontainers(disabledWithoutDocker = true)
class PanicButtonPostgresTests {
    private static final Instant PRESSED = Instant.parse("2026-12-28T15:09:44Z");
    private static final UUID VEHICLE = UUID.randomUUID();

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("pgvector/pgvector:0.8.7-pg16").asCompatibleSubstituteFor("postgres"))
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of(System.getProperty("fleetpulse.schema-sql"))),
                    "/docker-entrypoint-initdb.d/10-schema.sql");

    private JdbcClient jdbc;
    private JdbcSosAdapter adapter;

    @BeforeEach
    void seed() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        jdbc.sql("TRUNCATE account CASCADE").update();
        UUID account = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'A', 'FLEET', 'ACTIVE')")
                .param(account).update();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, plate, type, model, engine_state, doors_state)
                VALUES (?, ?, 'ABC-1234', 'TRUCK', 'Model', 'OFF', 'LOCKED')
                """).params(VEHICLE, account).update();
        adapter = new JdbcSosAdapter(jdbc);
    }

    @Test
    void savesThePlaceAndTheTimeOfTheButton() {
        adapter.savePanicButton(VEHICLE, PRESSED, new Position("1", -0.22, -78.51, PRESSED, 50.0, 90.0, true));

        assertThat(jdbc.sql("SELECT *, position->>'lat' AS lat, sent_at = '2026-12-28T15:09:44Z' AS same FROM sos_event")
                .query().singleRow())
                .containsEntry("source", "GT06").containsEntry("alert_id", null)
                .containsEntry("lat", "-0.22").containsEntry("same", true);
    }

    @Test
    void pressingAgainWhileItIsOpenIsTheSameSos() {
        press(Duration.ZERO);
        press(Duration.ZERO);
        press(Duration.ofSeconds(72));
        assertThat(saved()).isEqualTo(1);

        press(Duration.ofMinutes(6));
        assertThat(saved()).isEqualTo(2);
    }

    @Test
    void afterAnAdminAttendsItOnlyANewPressAsksForHelp() {
        press(Duration.ZERO);
        jdbc.sql("""
                WITH attended AS (INSERT INTO alert (vehicle_id, type, closed_at) VALUES (?, 'SOS', NOW()) RETURNING id)
                UPDATE sos_event SET alert_id = attended.id FROM attended
                """).param(VEHICLE).update();
        press(Duration.ZERO);
        assertThat(saved()).isEqualTo(1);

        press(Duration.ofSeconds(72));
        assertThat(saved()).isEqualTo(2);
    }

    private void press(Duration after) {
        adapter.savePanicButton(VEHICLE, PRESSED.plus(after), null);
    }

    private int saved() {
        return jdbc.sql("SELECT COUNT(*) FROM sos_event").query(Integer.class).single();
    }
}
