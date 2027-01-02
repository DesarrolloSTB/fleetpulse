package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.util.List;
import java.util.UUID;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

@Testcontainers(disabledWithoutDocker = true)
class AlertUpgradePostgresTests {
    @Container static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Test
    void repeatedUpgradeLeavesTheOldestOpenAlertOfEachType() {
        var database = new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        var jdbc = JdbcClient.create(database);
        var vehicle = VehicleFixtures.seed(jdbc).vehicleA1;
        jdbc.sql("DROP INDEX uk_alert_open_watch_type").update();
        jdbc.sql("ALTER TABLE trip_route DROP COLUMN reached_road").update();
        jdbc.sql("ALTER TABLE alert DROP CONSTRAINT alert_type_check").update();
        jdbc.sql("ALTER TABLE alert ADD CONSTRAINT alert_type_check CHECK (type <> 'POWER_CUT')").update();
        jdbc.sql("""
                INSERT INTO alert (vehicle_id, type, value, started_at)
                SELECT :vehicle, type, value, NOW() - minutes * INTERVAL '1 minute'
                FROM (VALUES ('OFF_ROUTE', 'first', 2), ('OFF_ROUTE', 'second', 1), ('LOW_BATTERY', 'only', 1),
                             ('SOS', 'one', 2), ('SOS', 'two', 1)) AS repeated (type, value, minutes)
                """).param("vehicle", vehicle).update();

        jdbc.sql("ALTER TABLE vehicle DROP COLUMN watch_since").update();
        jdbc.sql("UPDATE vehicle SET watch = TRUE WHERE id = ?").param(vehicle).update();
        jdbc.sql("ALTER TABLE alert DROP COLUMN lat, DROP COLUMN lon, DROP COLUMN position_at, DROP COLUMN answer").update();

        upgrade(database);
        upgrade(database);

        assertThat(jdbc.sql("SELECT value FROM alert WHERE closed_at IS NULL ORDER BY value").query(String.class).list())
                .containsExactly("first", "one", "only", "two");
        assertThat(jdbc.sql("""
                INSERT INTO alert (vehicle_id, type) VALUES (?, 'OFF_ROUTE') ON CONFLICT DO NOTHING
                """).param(vehicle).update()).isZero();
        assertThat(jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, 'POWER_CUT')").param(vehicle).update()).isOne();
        assertThat(jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, 'MOVED')").param(vehicle).update()).isOne();
        assertThat(jdbc.sql("SELECT id FROM vehicle WHERE watch_since IS NOT NULL").query(UUID.class).list()).containsExactly(vehicle);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM alert WHERE lat IS NULL AND position_at IS NULL AND answer IS NULL")
                .query(Integer.class).single()).isEqualTo(7);
        assertThat(jdbc.sql("SELECT COUNT(*) FROM trip_route WHERE reached_road").query(Integer.class).single()).isZero();

        assertThat(jdbc.sql("INSERT INTO alert (vehicle_id, type) VALUES (?, 'ZONE_LEFT')").param(vehicle).update()).isOne();

        // The server runs every file again when one changes, now with alerts of the new types (FTW-340).
        assertThatCode(() -> upgrade(database)).doesNotThrowAnyException();
    }

    private static void upgrade(DataSource database) {
        for (var version : List.of("197", "251", "307", "313", "376", "278-answer")) {
            var file = FleetPulseContainers.schemaSql().resolveSibling("upgrade-ftw-" + version + ".sql");
            new ResourceDatabasePopulator(new FileSystemResource(file)).execute(database);
        }
    }
}
