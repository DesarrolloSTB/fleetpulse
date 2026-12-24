package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-74: a paid checkout with GPS devices tells the team and the main admin, once. */
@Testcontainers(disabledWithoutDocker = true)
class GpsOrderPostgresTests {
    @Container
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();
    private final UUID account = UUID.randomUUID();
    private JdbcClient jdbc;
    private JdbcSubscriptionAdapter adapter;

    @BeforeEach
    void createAccount() {
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        adapter = new JdbcSubscriptionAdapter(jdbc);
        jdbc.sql("""
                INSERT INTO account (id, name, plan, status, phone_vehicles, gps_vehicles, contact_phone, city)
                VALUES (?, 'Andina', 'FLEET', 'PENDING_PAYMENT', 2, 8, '0990000000', 'Quito')
                """).param(account).update();
        addUser("ACCOUNT_ADMIN", "ana", true);
        addUser("DRIVER", "luis", false);
    }

    @Test
    void theFirstPaymentOrdersEveryGpsOnce() {
        pay("evt_1", 8);
        pay("evt_1", 8);

        assertThat(orders("GpsOrdered")).isEqualTo("8 Andina ana 0990000000 Quito -");
        assertThat(orders("GpsOrderReceived"))
                .isEqualTo("8 Andina ana 0990000000 Quito [\"ana-" + account + "@acme.test\"]");
    }

    @Test
    void aLaterPaymentOrdersOnlyTheAddedGps() {
        pay("evt_2", 8);
        jdbc.sql("DELETE FROM outbox_event WHERE account_id = ?").param(account).update();

        pay("evt_3", 10);
        pay("evt_4", 10);

        assertThat(orders("GpsOrdered")).startsWith("2 Andina");
    }

    @Test
    void phonesOnlyOrderNothing() {
        pay("evt_5", 0);

        assertThat(orders("GpsOrdered")).isNull();
    }

    private void pay(String eventId, int gpsVehicles) {
        Instant now = Instant.now();
        adapter.applyEvent(new PaymentNotification(eventId + account, PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED,
                now, account, null, null, Plan.FLEET, 2, gpsVehicles, BigDecimal.TEN, "USD"),
                current -> current.checkoutCompleted(Plan.FLEET, 2, gpsVehicles, null, null, now));
    }

    private String orders(String type) {
        return jdbc.sql("""
                SELECT string_agg(concat_ws(' ', data->>'devices', data->>'account', data->>'name', data->>'phone',
                    data->>'city', COALESCE(data->>'recipients', '-')), ' | ')
                FROM outbox_event WHERE account_id = ? AND type = ?
                """).param(account).param(type).query(String.class).optional().orElse(null);
    }

    private void addUser(String role, String name, boolean mainAdmin) {
        String unique = name + "-" + account;
        jdbc.sql("""
                INSERT INTO user_profile (account_id, keycloak_id, role, name, email, is_main_admin)
                VALUES (?, ?, ?, ?, ?, ?)
                """).param(account).param(unique).param(role).param(name).param(unique + "@acme.test")
                .param(mainAdmin).update();
    }
}
