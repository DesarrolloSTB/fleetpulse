package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-186: deleting an admin who attended an SOS keeps the SOS row with attended_by = NULL. */
@Testcontainers(disabledWithoutDocker = true)
class SosSchemaPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void deletingAdminWhoAttendedSosKeepsSosWithNullAttendedBy() {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        var f = VehicleFixtures.seed(jdbc);
        UUID sosId = UUID.randomUUID();
        jdbc.sql("INSERT INTO sos_event (id, vehicle_id, source, attended_by) VALUES (?, ?, 'APP', ?)")
                .params(sosId, f.vehicleA1, f.adminA).update();

        new JdbcUserDirectoryAdapter(jdbc).delete(f.accountA, f.adminA);

        assertThat(jdbc.sql("SELECT attended_by FROM sos_event WHERE id = ?")
                .param(sosId).query(UUID.class).optional()).isEmpty();
        assertThat(jdbc.sql("SELECT count(*) FROM sos_event WHERE id = ?")
                .param(sosId).query(Long.class).single()).isEqualTo(1);
    }

    @Test
    void upgradeScriptSetsOnDeleteSetNullIdempotently() throws Exception {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        // The constraint as QA has it today, without ON DELETE.
        jdbc.sql("ALTER TABLE sos_event DROP CONSTRAINT sos_event_attended_by_fkey").update();
        jdbc.sql("ALTER TABLE sos_event ADD CONSTRAINT sos_event_attended_by_fkey "
                + "FOREIGN KEY (attended_by) REFERENCES user_profile (id)").update();
        String upgrade = Files.readString(FleetPulseContainers.upgradeSql());
        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update();

        assertThat(jdbc.sql("SELECT confdeltype::text FROM pg_constraint WHERE conname = 'sos_event_attended_by_fkey'")
                .query(String.class).single()).isEqualTo("n");
    }
}
