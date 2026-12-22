package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.nio.file.Files;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-77: the real PostgreSQL schema stores Stripe ids and enforces one row per event id. */
@Testcontainers(disabledWithoutDocker = true)
class SubscriptionSchemaPostgresTests {

    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    private static JdbcClient jdbc;

    @BeforeAll
    static void connect() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @Test
    void accountStoresStripeIdsAndEventOrderWhileExistingRowsStayValid() {
        UUID accountId = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'Legacy', 'PERSONAL', 'ACTIVE')")
                .param(accountId).update();

        var row = jdbc.sql("""
                SELECT stripe_customer_id, stripe_subscription_id, last_event_at
                FROM account WHERE id = ?
                """).param(accountId).query().singleRow();
        assertThat(row.get("stripe_customer_id")).isNull();
        assertThat(row.get("stripe_subscription_id")).isNull();
        assertThat(row.get("last_event_at")).isNull();

        jdbc.sql("""
                UPDATE account SET stripe_customer_id = 'cus_1', stripe_subscription_id = 'sub_1',
                                   last_event_at = NOW()
                WHERE id = ?
                """).param(accountId).update();
    }

    @Test
    void backfillCountsRegisteredVehiclesOnceForLegacyAccounts() throws Exception {
        UUID legacy = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'Legacy', 'FLEET', 'ACTIVE')")
                .param(legacy).update();
        seedVehicle(legacy, "PHONE");
        seedVehicle(legacy, "PHONE");
        seedVehicle(legacy, "GT06");
        seedVehicle(legacy, "OSMAND");
        seedVehicle(legacy, null); // registered without a device: counts as PHONE

        UUID paid = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO account (id, name, plan, status, phone_vehicles, gps_vehicles)
                VALUES (?, 'Paid', 'FLEET', 'ACTIVE', 5, 0)
                """).param(paid).update();
        seedVehicle(paid, "PHONE");

        String upgrade = Files.readString(FleetPulseContainers.upgradeSql());
        jdbc.sql(upgrade).update();
        jdbc.sql(upgrade).update(); // the migration can run more than once

        var legacyCounts = jdbc.sql("SELECT phone_vehicles, gps_vehicles FROM account WHERE id = ?")
                .param(legacy).query().singleRow();
        assertThat(legacyCounts.get("phone_vehicles")).isEqualTo(3);
        assertThat(legacyCounts.get("gps_vehicles")).isEqualTo(2);
        var paidCounts = jdbc.sql("SELECT phone_vehicles, gps_vehicles FROM account WHERE id = ?")
                .param(paid).query().singleRow();
        assertThat(paidCounts.get("phone_vehicles")).isEqualTo(5);
        assertThat(paidCounts.get("gps_vehicles")).isEqualTo(0);
    }

    private static void seedVehicle(UUID accountId, String deviceType) {
        UUID vehicleId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, plate, type, model, engine_state, doors_state)
                VALUES (?, ?, ?, 'TRUCK', 'Hino', 'OFF', 'LOCKED')
                """).params(vehicleId, accountId, "PBA-" + vehicleId.toString().substring(0, 6)).update();
        if (deviceType != null) {
            jdbc.sql("""
                    INSERT INTO gps_device (id, vehicle_id, type, installation_status)
                    VALUES (?, ?, ?, 'INSTALLED')
                    """).params(UUID.randomUUID(), vehicleId, deviceType).update();
        }
    }

    @Test
    void onePaymentPerGatewayEventId() {
        UUID accountId = UUID.randomUUID();
        jdbc.sql("INSERT INTO account (id, name, plan, status) VALUES (?, 'Pay', 'FLEET', 'ACTIVE')")
                .param(accountId).update();
        jdbc.sql("""
                INSERT INTO payment (account_id, kind, amount, gateway_id, status, paid_at)
                VALUES (?, 'SUBSCRIPTION', 120.00, 'evt_dup', 'PAID', NOW())
                """).param(accountId).update();

        assertThatThrownBy(() -> jdbc.sql("""
                INSERT INTO payment (account_id, kind, amount, gateway_id, status, paid_at)
                VALUES (?, 'SUBSCRIPTION', 120.00, 'evt_dup', 'PAID', NOW())
                """).param(accountId).update())
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
