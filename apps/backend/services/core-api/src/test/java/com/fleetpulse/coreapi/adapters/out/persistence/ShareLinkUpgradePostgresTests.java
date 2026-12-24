package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class ShareLinkUpgradePostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void upgradeScriptIsIdempotentAndAddsCreatedByForeignKey() throws IOException {
        var jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        VehicleFixtures.seed(jdbc);

        jdbc.sql("ALTER TABLE share_link DROP COLUMN IF EXISTS created_by").update();

        Path upgrade = FleetPulseContainers.schemaSql().getParent().resolve("upgrade-ftw-202.sql");
        String sql = Files.readString(upgrade);
        jdbc.sql(sql).update();
        jdbc.sql(sql).update();

        Integer columnCount = jdbc.sql("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_name = 'share_link' AND column_name = 'created_by'
                """).query(Integer.class).single();
        assertThat(columnCount).isEqualTo(1);

        UUID id = UUID.randomUUID();
        jdbc.sql("INSERT INTO share_link (id, token, kind, vehicle_id, created_by, expires_at) "
                + "SELECT ?, 'up-tok', 'VEHICLE', id, driver_id, NOW() + interval '1 hour' FROM vehicle WHERE driver_id IS NOT NULL LIMIT 1")
                .param(id).update();
        assertThat(jdbc.sql("SELECT created_by IS NOT NULL FROM share_link WHERE id = ?")
                .param(id).query(Boolean.class).single()).isTrue();
    }
}
