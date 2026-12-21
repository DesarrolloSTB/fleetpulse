package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentRecord;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcSubscriptionAdapter implements SubscriptionPort {
    private static final String SELECT_SUBSCRIPTION = """
            SELECT a.id, a.plan, a.status, a.grace_until, a.gps_vehicles, a.phone_vehicles,
                   a.stripe_customer_id, a.stripe_subscription_id, a.last_event_at
            FROM account a
            """;
    private final JdbcClient jdbc;

    public JdbcSubscriptionAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Subscription> findBySubject(String subject) {
        return jdbc.sql(SELECT_SUBSCRIPTION + """
                JOIN user_profile p ON p.account_id = a.id
                WHERE p.keycloak_id = :subject
                """).param("subject", subject)
                .query(SubscriptionRow.class)
                .optional()
                .map(SubscriptionRow::toSubscription);
    }

    @Override
    public Optional<Subscription> findById(UUID accountId) {
        return jdbc.sql(SELECT_SUBSCRIPTION + " WHERE a.id = :id")
                .param("id", accountId)
                .query(SubscriptionRow.class)
                .optional()
                .map(SubscriptionRow::toSubscription);
    }

    @Override
    public Optional<Subscription> findByStripeCustomerOrSubscription(String customerId,
                                                                     String subscriptionId) {
        if (subscriptionId != null && !subscriptionId.isBlank()) {
            Optional<Subscription> bySubscription = jdbc.sql(SELECT_SUBSCRIPTION
                    + " WHERE a.stripe_subscription_id = :subscriptionId")
                    .param("subscriptionId", subscriptionId)
                    .query(SubscriptionRow.class)
                    .optional()
                    .map(SubscriptionRow::toSubscription);
            if (bySubscription.isPresent()) {
                return bySubscription;
            }
        }
        if (customerId != null && !customerId.isBlank()) {
            return jdbc.sql(SELECT_SUBSCRIPTION + " WHERE a.stripe_customer_id = :customerId")
                    .param("customerId", customerId)
                    .query(SubscriptionRow.class)
                    .optional()
                    .map(SubscriptionRow::toSubscription);
        }
        return Optional.empty();
    }

    @Override
    public Optional<String> findAdminEmail(String subject) {
        return jdbc.sql("SELECT email FROM user_profile WHERE keycloak_id = :subject")
                .param("subject", subject)
                .query(String.class)
                .optional();
    }

    @Override
    public List<Subscription> findDueForAdvance(Instant now) {
        return jdbc.sql(SELECT_SUBSCRIPTION + """
                WHERE a.status IN ('GRACE', 'READ_ONLY')
                  AND a.grace_until IS NOT NULL
                  AND a.grace_until <= :now
                """)
                .param("now", timestamp(now), Types.TIMESTAMP_WITH_TIMEZONE)
                .query(SubscriptionRow.class)
                .list()
                .stream()
                .map(SubscriptionRow::toSubscription)
                .toList();
    }

    @Override
    public void save(Subscription subscription) {
        jdbc.sql("""
                UPDATE account
                SET plan = :plan, status = :status, grace_until = :graceUntil,
                    phone_vehicles = :phoneVehicles, gps_vehicles = :gpsVehicles,
                    stripe_customer_id = :stripeCustomerId,
                    stripe_subscription_id = :stripeSubscriptionId,
                    last_event_at = :lastEventAt
                WHERE id = :id
                """)
                .param("plan", subscription.plan().name())
                .param("status", subscription.status().name())
                .param("graceUntil", timestamp(subscription.graceUntil()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("phoneVehicles", subscription.phoneVehicles())
                .param("gpsVehicles", subscription.gpsVehicles())
                .param("stripeCustomerId", subscription.stripeCustomerId(), Types.VARCHAR)
                .param("stripeSubscriptionId", subscription.stripeSubscriptionId(), Types.VARCHAR)
                .param("lastEventAt", timestamp(subscription.lastEventAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .param("id", subscription.accountId())
                .update();
    }

    @Override
    @Transactional
    public boolean applyEvent(PaymentRecord payment, Subscription subscription) {
        // WHERE NOT EXISTS keeps a repeated event id from inserting twice without aborting the transaction.
        int inserted = jdbc.sql("""
                INSERT INTO payment (id, account_id, kind, amount, currency, gateway_id, status, paid_at)
                SELECT :id, :accountId, 'SUBSCRIPTION', :amount, :currency, :eventId, :status, :paidAt
                WHERE NOT EXISTS (SELECT 1 FROM payment WHERE gateway_id = :eventId)
                """)
                .param("id", UUID.randomUUID())
                .param("accountId", payment.accountId())
                .param("amount", payment.amount())
                .param("currency", payment.currency())
                .param("eventId", payment.eventId())
                .param("status", payment.status().name())
                .param("paidAt", timestamp(payment.paidAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        if (inserted == 0) {
            return false;
        }
        save(subscription);
        return true;
    }

    private static OffsetDateTime timestamp(Instant instant) {
        return instant == null ? null : OffsetDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    record SubscriptionRow(UUID id, String plan, String status, OffsetDateTime graceUntil,
                           int phoneVehicles, int gpsVehicles, String stripeCustomerId,
                           String stripeSubscriptionId, OffsetDateTime lastEventAt) {

        Subscription toSubscription() {
            return new Subscription(
                    id,
                    Plan.valueOf(plan),
                    AccountStatus.valueOf(status),
                    graceUntil == null ? null : graceUntil.toInstant(),
                    phoneVehicles,
                    gpsVehicles,
                    stripeCustomerId,
                    stripeSubscriptionId,
                    lastEventAt == null ? null : lastEventAt.toInstant());
        }
    }
}
