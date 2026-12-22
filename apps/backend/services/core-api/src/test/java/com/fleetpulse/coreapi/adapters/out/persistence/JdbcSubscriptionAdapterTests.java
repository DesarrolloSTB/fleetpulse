package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

/** FTW-77: the JDBC adapter reads and saves the subscription columns of the account table. */
class JdbcSubscriptionAdapterTests {
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final Instant GRACE = Instant.parse("2026-12-10T12:00:00Z");
    private static final Instant EVENT = Instant.parse("2026-12-03T12:00:00Z");

    private EmbeddedDatabase database;
    private JdbcClient jdbc;
    private JdbcSubscriptionAdapter adapter;

    @BeforeEach
    void setUp() {
        database = new EmbeddedDatabaseBuilder().generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2).build();
        jdbc = JdbcClient.create(database);
        jdbc.sql("""
                CREATE TABLE account (id UUID PRIMARY KEY, plan VARCHAR, status VARCHAR,
                    grace_until TIMESTAMP WITH TIME ZONE, gps_vehicles INT, phone_vehicles INT,
                    stripe_customer_id VARCHAR, stripe_subscription_id VARCHAR,
                    last_event_at TIMESTAMP WITH TIME ZONE, open_checkout_session_id VARCHAR)
                """).update();
        jdbc.sql("CREATE TABLE user_profile (account_id UUID, keycloak_id VARCHAR, email VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE payment (id UUID PRIMARY KEY, account_id UUID, kind VARCHAR,
                    amount NUMERIC(10, 2), currency CHAR(3), gateway_id VARCHAR, status VARCHAR,
                    paid_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                INSERT INTO account (id, plan, status, grace_until, gps_vehicles, phone_vehicles,
                                     stripe_customer_id, stripe_subscription_id, last_event_at)
                VALUES (?, 'FLEET', 'GRACE', ?, 8, 2, 'cus_1', 'sub_1', ?)
                """).params(ACCOUNT, OffsetDateTime.ofInstant(GRACE, ZoneOffset.UTC),
                        OffsetDateTime.ofInstant(EVENT, ZoneOffset.UTC)).update();
        jdbc.sql("INSERT INTO user_profile VALUES (?, 'admin-a', 'ana@acme.test')").param(ACCOUNT).update();
        adapter = new JdbcSubscriptionAdapter(jdbc);
    }

    @AfterEach
    void closeDatabase() {
        database.shutdown();
    }

    @Test
    void readsTheSubscriptionOfTheAdmin() {
        assertThat(adapter.findBySubject("admin-a")).contains(new Subscription(
                ACCOUNT, Plan.FLEET, AccountStatus.GRACE, GRACE, 2, 8, "cus_1", "sub_1", EVENT));
        assertThat(adapter.findBySubject("unknown")).isEmpty();
        assertThat(adapter.findAdminEmail("admin-a")).contains("ana@acme.test");
    }

    @Test
    void savesStatusPlanCountsAndNullableFields() {
        Subscription updated = new Subscription(ACCOUNT, Plan.BUSINESS, AccountStatus.ACTIVE, null,
                2, 6, "cus_1", "sub_1", EVENT.plusSeconds(30));

        adapter.save(updated);

        assertThat(adapter.findBySubject("admin-a")).contains(updated);
    }

    @Test
    void findsTheAccountByIdAndByStripeIds() {
        assertThat(adapter.findById(ACCOUNT)).isPresent();
        assertThat(adapter.findById(UUID.randomUUID())).isEmpty();
        assertThat(adapter.findByStripeCustomerOrSubscription("cus_1", null)).isPresent();
        assertThat(adapter.findByStripeCustomerOrSubscription(null, "sub_1")).isPresent();
        assertThat(adapter.findByStripeCustomerOrSubscription("cus_missing", "sub_missing")).isEmpty();
    }

    @Test
    void findsOnlyGraceOrReadOnlyAccountsWhoseDeadlineHasBeenReached() {
        UUID readOnly = UUID.randomUUID();
        UUID active = UUID.randomUUID();
        UUID future = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO account (id, plan, status, grace_until, gps_vehicles, phone_vehicles,
                                     stripe_customer_id, stripe_subscription_id, last_event_at)
                VALUES (?, 'FLEET', 'READ_ONLY', ?, 0, 1, NULL, NULL, NULL)
                """).params(readOnly, OffsetDateTime.ofInstant(GRACE, ZoneOffset.UTC)).update();
        jdbc.sql("""
                INSERT INTO account (id, plan, status, grace_until, gps_vehicles, phone_vehicles,
                                     stripe_customer_id, stripe_subscription_id, last_event_at)
                VALUES (?, 'FLEET', 'ACTIVE', NULL, 0, 1, NULL, NULL, NULL)
                """).params(active).update();
        jdbc.sql("""
                INSERT INTO account (id, plan, status, grace_until, gps_vehicles, phone_vehicles,
                                     stripe_customer_id, stripe_subscription_id, last_event_at)
                VALUES (?, 'FLEET', 'GRACE', ?, 0, 1, NULL, NULL, NULL)
                """).params(future, OffsetDateTime.ofInstant(GRACE.plusSeconds(60), ZoneOffset.UTC)).update();

        assertThat(adapter.findDueForAdvance(GRACE))
                .extracting(Subscription::accountId)
                .containsExactlyInAnyOrder(ACCOUNT, readOnly);
        assertThat(adapter.findDueForAdvance(GRACE.minusSeconds(1))).isEmpty();
    }

    @Test
    void applyEventSavesThePaymentOnceAndTheAccountInTheSameTransaction() {
        PaymentNotification checkout = notification("evt_checkout_1",
                PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED, EVENT.plusSeconds(60));
        Subscription active = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.ACTIVE, null,
                2, 8, "cus_1", "sub_1", EVENT.plusSeconds(60));

        assertThat(adapter.applyEvent(checkout, current -> current.checkoutCompleted(
                Plan.FLEET, 2, 8, "cus_1", "sub_1", EVENT.plusSeconds(60)))).isTrue();
        assertThat(adapter.findById(ACCOUNT)).contains(active);
        var payment = jdbc.sql("SELECT gateway_id, status, amount, currency, paid_at FROM payment")
                .query().singleRow();
        assertThat(payment.get("gateway_id")).isEqualTo("evt_checkout_1");
        assertThat(payment.get("status")).isEqualTo("PAID");
        assertThat((BigDecimal) payment.get("amount")).isEqualByComparingTo("824.00");
        assertThat(payment.get("currency").toString().trim()).isEqualTo("USD");

        // A repeated event id is recorded once and never moves the account again.
        assertThat(adapter.applyEvent(checkout, current -> new Subscription(ACCOUNT, Plan.FLEET,
                AccountStatus.CANCELED, null, 2, 8, "cus_1", "sub_1", EVENT.plusSeconds(90)))).isFalse();

        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isEqualTo(1);
        assertThat(adapter.findById(ACCOUNT)).contains(active);
    }

    @Test
    void applyEventResolvesTheAccountByStripeIdsAndTheChangeSeesTheLatestState() {
        // The seeded account is GRACE with lastEventAt EVENT; the change runs on the locked row.
        PaymentNotification invoice = notification("evt_invoice_1",
                PaymentNotification.Type.INVOICE_PAID, EVENT.plusSeconds(30));

        assertThat(adapter.applyEvent(invoice,
                current -> current.paymentConfirmed(EVENT.plusSeconds(30)))).isTrue();

        Subscription confirmed = adapter.findById(ACCOUNT).orElseThrow();
        assertThat(confirmed.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(confirmed.lastEventAt()).isEqualTo(EVENT.plusSeconds(30));
        var payment = jdbc.sql("SELECT status, paid_at FROM payment WHERE gateway_id = 'evt_invoice_1'")
                .query().singleRow();
        assertThat(payment.get("status")).isEqualTo("PAID");
        assertThat(payment.get("paid_at")).isNotNull();
    }

    @Test
    void applyLockedChangeMovesTheLatestStateAndReportsWhenNothingMoved() {
        assertThat(adapter.applyLockedChange(ACCOUNT,
                current -> current.paymentConfirmed(EVENT.plusSeconds(30)))).isTrue();
        assertThat(adapter.findById(ACCOUNT).orElseThrow().status()).isEqualTo(AccountStatus.ACTIVE);

        // A change that does not move the account saves nothing; a missing account is false.
        assertThat(adapter.applyLockedChange(ACCOUNT, current -> current)).isFalse();
        assertThat(adapter.applyLockedChange(UUID.randomUUID(), current -> current)).isFalse();
    }

    @Test
    void remembersTheOpenCheckoutSessionOfTheAccount() {
        // Review 7: only one open signup checkout per account; the session id is remembered.
        assertThat(adapter.findOpenCheckoutSession(ACCOUNT)).isEmpty();

        adapter.saveOpenCheckoutSession(ACCOUNT, "cs_test_1");

        assertThat(adapter.findOpenCheckoutSession(ACCOUNT)).contains("cs_test_1");
        assertThat(adapter.findOpenCheckoutSession(UUID.randomUUID())).isEmpty();

        // Once its payment is applied, the account may open another checkout.
        adapter.applyEvent(notification("evt_done", PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED,
                EVENT), current -> current);
        assertThat(adapter.findOpenCheckoutSession(ACCOUNT)).isEmpty();
    }

    private static PaymentNotification notification(String eventId, PaymentNotification.Type type,
                                                    Instant createdAt) {
        return new PaymentNotification(eventId, type, createdAt, ACCOUNT, "cus_1", "sub_1",
                Plan.FLEET, 2, 8, new BigDecimal("824.00"), "USD");
    }
}