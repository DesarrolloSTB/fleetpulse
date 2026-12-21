package com.fleetpulse.coreapi.adapters.out.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * FTW-77 review 5: two webhook events for the same account at the same time serialize on the
 * account row; the second one decides on the state the first one committed, so no write is lost
 * (for example the subscription id going back to null).
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:payment-concurrency-test;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000"})
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PaymentEventConcurrencyTests {

    private static final Instant BASE = Instant.parse("2026-12-03T12:00:00Z");

    @Autowired
    private JdbcSubscriptionAdapter adapter;
    @Autowired
    private JdbcClient jdbc;
    @MockitoBean
    private JwtDecoder decoder;

    @BeforeAll
    void createTables() {
        jdbc.sql("""
                CREATE TABLE account (
                    id UUID PRIMARY KEY, plan VARCHAR, status VARCHAR,
                    grace_until TIMESTAMP WITH TIME ZONE, gps_vehicles INT, phone_vehicles INT,
                    stripe_customer_id VARCHAR, stripe_subscription_id VARCHAR,
                    last_event_at TIMESTAMP WITH TIME ZONE
                )
                """).update();
        jdbc.sql("""
                CREATE TABLE payment (
                    id UUID PRIMARY KEY, account_id UUID, kind VARCHAR, amount NUMERIC(10, 2),
                    currency CHAR(3), gateway_id VARCHAR, status VARCHAR,
                    paid_at TIMESTAMP WITH TIME ZONE
                )
                """).update();
    }

    @Test
    void concurrentEventsSerializeOnTheAccountRowAndNeitherWriteIsLost() throws Exception {
        UUID accountId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO account (id, plan, status, phone_vehicles, gps_vehicles,
                                     stripe_customer_id, stripe_subscription_id)
                VALUES (?, 'FLEET', 'ACTIVE', 2, 8, 'cus_1', 'sub_1')
                """).param(accountId).update();
        AtomicReference<Subscription> seenBySecond = new AtomicReference<>();
        CountDownLatch secondStarted = new CountDownLatch(1);

        // The first event holds the row lock for a moment while it applies a checkout.
        Thread first = new Thread(() -> adapter.applyEvent(
                event("evt_a", accountId, BASE.plusSeconds(60), "sub_9"),
                current -> {
                    sleep(300);
                    return current.checkoutCompleted(Plan.BUSINESS, 3, 9, "cus_1", "sub_9",
                            BASE.plusSeconds(60));
                }));
        // The second event starts while the first holds the lock: it must wait and then see the
        // committed state of the first (BUSINESS, sub_9), never the stale ACTIVE/FLEET snapshot.
        Thread second = new Thread(() -> {
            secondStarted.countDown();
            adapter.applyEvent(
                    event("evt_b", accountId, BASE.plusSeconds(90), "sub_9"),
                    current -> {
                        seenBySecond.set(current);
                        return current.paymentConfirmed(BASE.plusSeconds(90));
                    });
        });

        first.start();
        secondStarted.await(5, TimeUnit.SECONDS);
        second.start();
        first.join(TimeUnit.SECONDS.toMillis(10));
        second.join(TimeUnit.SECONDS.toMillis(10));

        assertThat(seenBySecond.get()).isNotNull();
        assertThat(seenBySecond.get().plan()).isEqualTo(Plan.BUSINESS);
        assertThat(seenBySecond.get().stripeSubscriptionId()).isEqualTo("sub_9");
        Subscription finalState = adapter.findById(accountId).orElseThrow();
        assertThat(finalState.plan()).isEqualTo(Plan.BUSINESS);
        assertThat(finalState.phoneVehicles()).isEqualTo(3);
        assertThat(finalState.gpsVehicles()).isEqualTo(9);
        assertThat(finalState.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(finalState.stripeSubscriptionId()).isEqualTo("sub_9");
        assertThat(finalState.lastEventAt()).isEqualTo(BASE.plusSeconds(90));
        // Both events were recorded once each; neither transaction was lost.
        assertThat(jdbc.sql("SELECT COUNT(*) FROM payment").query(Integer.class).single()).isEqualTo(2);
    }

    private static PaymentNotification event(String eventId, UUID accountId, Instant createdAt,
                                             String subscriptionId) {
        return new PaymentNotification(eventId, PaymentNotification.Type.INVOICE_PAID, createdAt,
                accountId, "cus_1", subscriptionId, null, null, null,
                new BigDecimal("112.00"), "USD");
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}