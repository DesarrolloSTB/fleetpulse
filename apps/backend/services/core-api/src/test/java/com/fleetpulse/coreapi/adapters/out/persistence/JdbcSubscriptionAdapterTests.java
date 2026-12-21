package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentRecord;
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
                    last_event_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("CREATE TABLE user_profile (account_id UUID, keycloak_id VARCHAR, email VARCHAR)").update();
        jdbc.sql("""
                CREATE TABLE payment (id UUID PRIMARY KEY, account_id UUID, kind VARCHAR,
                    amount NUMERIC(10, 2), currency CHAR(3), gateway_id VARCHAR, status VARCHAR,
                    paid_at TIMESTAMP WITH TIME ZONE)
                """).update();
        jdbc.sql("""
                INSERT INTO account VALUES (?, 'FLEET', 'GRACE', ?, 8, 2, 'cus_1', 'sub_1', ?)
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
                INSERT INTO account VALUES (?, 'FLEET', 'READ_ONLY', ?, 0, 1, NULL, NULL, NULL)
                """).params(readOnly, OffsetDateTime.ofInstant(GRACE, ZoneOffset.UTC)).update();
        jdbc.sql("""
                INSERT INTO account VALUES (?, 'FLEET', 'ACTIVE', NULL, 0, 1, NULL, NULL, NULL)
                """).params(active).update();
        jdbc.sql("""
                INSERT INTO account VALUES (?, 'FLEET', 'GRACE', ?, 0, 1, NULL, NULL, NULL)
                """).params(future, OffsetDateTime.ofInstant(GRACE.plusSeconds(60), ZoneOffset.UTC)).update();

        assertThat(adapter.findDueForAdvance(GRACE))
                .extracting(Subscription::accountId)
                .containsExactlyInAnyOrder(ACCOUNT, readOnly);
        assertThat(adapter.findDueForAdvance(GRACE.minusSeconds(1))).isEmpty();
    }

    @Test
    void applyEventSavesThePaymentOnceAndTheAccountInTheSameTransaction() {
        Subscription active = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.ACTIVE, null,
                2, 8, "cus_1", "sub_1", EVENT.plusSeconds(60));
        PaymentRecord paid = new PaymentRecord(ACCOUNT, "evt_checkout_1", new BigDecimal("824.00"),
                "USD", PaymentRecord.Status.PAID, EVENT.plusSeconds(60));

        assertThat(adapter.applyEvent(paid, active)).isTrue();
        assertThat(adapter.findById(ACCOUNT)).contains(active);
        var payment = jdbc.sql("SELECT gateway_id, status, amount, currency, paid_at FROM payment")
                .query().singleRow();
        assertThat(payment.get("gateway_id")).isEqualTo("evt_checkout_1");
        assertThat(payment.get("status")).isEqualTo("PAID");
        assertThat((BigDecimal) payment.get("amount")).isEqualByComparingTo("824.00");
        assertThat(payment.get("currency").toString().trim()).isEqualTo("USD");

        Subscription canceled = new Subscription(ACCOUNT, Plan.FLEET, AccountStatus.CANCELED, null,
                2, 8, "cus_1", "sub_1", EVENT.plusSeconds(90));
        assertThat(adapter.applyEvent(paid, canceled)).isFalse();

        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isEqualTo(1);
        assertThat(adapter.findById(ACCOUNT)).contains(active);
    }
}
