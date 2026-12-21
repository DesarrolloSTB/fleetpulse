package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.coreapi.support.FleetPulseContainers;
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
