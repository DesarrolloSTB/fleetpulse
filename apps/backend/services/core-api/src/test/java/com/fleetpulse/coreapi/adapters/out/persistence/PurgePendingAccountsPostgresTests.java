package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.usecase.PurgePendingAccountsUseCase;
import com.fleetpulse.coreapi.support.FleetPulseContainers;
import com.fleetpulse.coreapi.support.VehicleFixtures;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** FTW-184: nightly pending-account purge locks rows, expires open checkouts, and rolls back on failure. */
@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
class PurgePendingAccountsPostgresTests {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer POSTGRES = FleetPulseContainers.postgres();

    @Autowired
    private PurgePendingAccountsUseCase purgePendingAccounts;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private IdentityProviderPort identity;
    @MockitoBean
    private PaymentGateway gateway;

    private VehicleFixtures f;

    @BeforeEach
    void seed() {
        jdbc.sql("DELETE FROM payment").update();
        jdbc.sql("DELETE FROM user_profile").update();
        jdbc.sql("DELETE FROM account").update();
        f = VehicleFixtures.seed(jdbc);
        jdbc.sql("UPDATE account SET status = 'PENDING_PAYMENT', created_at = now() - interval '30 days'").update();
    }

    private long accounts() {
        return jdbc.sql("SELECT count(*) FROM account").query(Long.class).single();
    }

    @Test
    void accountPaidDuringPurgeSurvivesAndKeycloakUserIsNotDeleted() {
        jdbc.sql("UPDATE account SET open_checkout_session_id = 'cs_open_a' WHERE id = ?")
                .param(f.accountA).update();
        when(gateway.openCheckoutUrl("cs_open_a")).thenAnswer(inv -> {
            jdbc.sql("UPDATE account SET status = 'ACTIVE' WHERE id = ?").param(f.accountA).update();
            return "https://checkout.stripe.test/cs_open_a";
        });

        int purged = purgePendingAccounts.purgeOlderThan(Duration.ofDays(7));

        assertThat(purged).isEqualTo(1);
        assertThat(accounts()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountA).query(Long.class).single())
                .isEqualTo(1);
        verify(identity, never()).deleteUser("admin-a");
        verify(identity).deleteUser("admin-b");
    }

    @Test
    void oneFailureDoesNotStopOthersAndKeycloakFailureRollsBackDelete() {
        doThrow(new IllegalStateException("keycloak down")).when(identity).deleteUser("admin-a");
        doThrow(new IllegalStateException("keycloak down")).when(identity).deleteUser("driver-a");
        doThrow(new IllegalStateException("keycloak down")).when(identity).deleteUser("owner-a");

        int purged = purgePendingAccounts.purgeOlderThan(Duration.ofDays(7));

        assertThat(purged).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountA).query(Long.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountB).query(Long.class).single())
                .isZero();
    }

    @Test
    void accountWithPaymentRowIsSkippedAndOthersAreDeleted() {
        jdbc.sql("INSERT INTO payment (account_id, kind, amount, gateway_id, status) "
                        + "VALUES (?, 'SUBSCRIPTION', 1, 'x', 'FAILED')")
                .param(f.accountA).update();

        int purged = purgePendingAccounts.purgeOlderThan(Duration.ofDays(7));

        assertThat(purged).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountA).query(Long.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM payment WHERE account_id = ?").param(f.accountA).query(Long.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountB).query(Long.class).single())
                .isZero();
        verify(identity, never()).deleteUser("admin-a");
        verify(identity).deleteUser("admin-b");
    }

    @Test
    void accountWithoutOpenCheckoutIsPurgedWhenStripeHasNoKey() {
        jdbc.sql("UPDATE account SET open_checkout_session_id = 'cs_open_a' WHERE id = ?")
                .param(f.accountA).update();
        when(gateway.openCheckoutUrl(anyString())).thenThrow(new IllegalStateException("Stripe is not configured"));

        int purged = purgePendingAccounts.purgeOlderThan(Duration.ofDays(7));

        assertThat(purged).isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountA).query(Long.class).single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT count(*) FROM account WHERE id = ?").param(f.accountB).query(Long.class).single())
                .isZero();
    }
}
