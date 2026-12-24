package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.PaymentNotification;
import com.fleetpulse.coreapi.domain.account.PaymentRecord;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.math.BigDecimal;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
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
    public boolean applyEvent(PaymentNotification event, Function<Subscription, Subscription> change) {
        Optional<Subscription> resolved = resolve(event);
        if (resolved.isEmpty()) {
            return false;
        }
        UUID accountId = resolved.get().accountId();
        // The row lock serializes concurrent events and the daily job: the change below runs on
        // the latest committed state, never on a stale snapshot (FTW-77 review 5).
        Subscription latest = findForUpdate(accountId).orElse(null);
        if (latest == null) {
            return false;
        }
        PaymentRecord payment = new PaymentRecord(accountId, event.eventId(),
                event.amount() == null ? BigDecimal.ZERO : event.amount(),
                event.currency() == null ? "USD" : event.currency(),
                statusOf(event), paidAtOf(event));
        // WHERE NOT EXISTS keeps a repeated event id from inserting twice without aborting the transaction.
        int inserted = jdbc.sql("""
                INSERT INTO payment (id, account_id, kind, amount, currency, gateway_id, status, paid_at)
                SELECT :id, :accountId, 'SUBSCRIPTION', :amount, :currency, :eventId, :status, :paidAt
                WHERE NOT EXISTS (SELECT 1 FROM payment WHERE gateway_id = :eventId)
                """)
                .param("id", UUID.randomUUID())
                .param("accountId", accountId)
                .param("amount", payment.amount())
                .param("currency", payment.currency())
                .param("eventId", payment.eventId())
                .param("status", payment.status().name())
                .param("paidAt", timestamp(payment.paidAt()), Types.TIMESTAMP_WITH_TIMEZONE)
                .update();
        if (inserted == 0) {
            return false;
        }
        boolean checkout = event.type() == PaymentNotification.Type.CHECKOUT_SESSION_COMPLETED;
        if (checkout) {
            saveOpenCheckoutSession(accountId, null);
        }
        Subscription updated = change.apply(latest);
        if (!updated.equals(latest)) {
            save(updated);
            int devices = latest.gpsToInstall(updated.gpsVehicles());
            if (checkout && devices > 0) {
                orderInstallation(accountId, devices);
            }
        }
        return true;
    }

    /** One event for the team of FleetPulse and one for the main admin (FTW-74). n8n sends both emails. */
    private void orderInstallation(UUID accountId, int devices) {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                SELECT event.type, a.id, event.data || jsonb_build_object('devices', CAST(:devices AS int),
                    'account', a.name, 'name', p.name, 'phone', a.contact_phone, 'city', a.city)
                FROM account a JOIN user_profile p ON p.account_id = a.id AND p.is_main_admin
                CROSS JOIN LATERAL (VALUES
                    ('GpsOrdered', CAST('{}' AS jsonb)),
                    ('GpsOrderReceived', jsonb_build_object('recipients', jsonb_build_array(p.email)))
                ) AS event (type, data)
                WHERE a.id = :accountId
                """).param("devices", devices).param("accountId", accountId).update();
    }

    @Override
    @Transactional
    public boolean applyLockedChange(UUID accountId, Function<Subscription, Subscription> change) {
        Subscription latest = findForUpdate(accountId).orElse(null);
        if (latest == null) {
            return false;
        }
        Subscription updated = change.apply(latest);
        if (updated.equals(latest)) {
            return false;
        }
        save(updated);
        return true;
    }

    @Override
    public Optional<String> findOpenCheckoutSession(UUID accountId) {
        return jdbc.sql("SELECT open_checkout_session_id FROM account WHERE id = :id")
                .param("id", accountId)
                .query(String.class)
                .optional();
    }

    @Override
    public void saveOpenCheckoutSession(UUID accountId, String sessionId) {
        jdbc.sql("UPDATE account SET open_checkout_session_id = :sessionId WHERE id = :id")
                .param("sessionId", sessionId, Types.VARCHAR)
                .param("id", accountId)
                .update();
    }

    private Optional<Subscription> resolve(PaymentNotification event) {
        if (event.accountId() != null) {
            Optional<Subscription> byId = findById(event.accountId());
            if (byId.isPresent()) {
                return byId;
            }
        }
        return findByStripeCustomerOrSubscription(event.stripeCustomerId(), event.stripeSubscriptionId());
    }

    private Optional<Subscription> findForUpdate(UUID accountId) {
        return jdbc.sql(SELECT_SUBSCRIPTION + " WHERE a.id = :id FOR UPDATE")
                .param("id", accountId)
                .query(SubscriptionRow.class)
                .optional()
                .map(SubscriptionRow::toSubscription);
    }

    private static PaymentRecord.Status statusOf(PaymentNotification event) {
        return switch (event.type()) {
            case CHECKOUT_SESSION_COMPLETED, INVOICE_PAID -> PaymentRecord.Status.PAID;
            case INVOICE_PAYMENT_FAILED -> PaymentRecord.Status.FAILED;
            case CUSTOMER_SUBSCRIPTION_DELETED -> PaymentRecord.Status.PENDING;
        };
    }

    private static Instant paidAtOf(PaymentNotification event) {
        return statusOf(event) == PaymentRecord.Status.PAID ? event.createdAt() : null;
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