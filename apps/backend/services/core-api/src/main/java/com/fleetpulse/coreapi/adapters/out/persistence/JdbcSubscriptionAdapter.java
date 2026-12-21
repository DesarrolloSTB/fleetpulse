package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSubscriptionAdapter implements SubscriptionPort {
    private final JdbcClient jdbc;

    public JdbcSubscriptionAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Subscription> findBySubject(String subject) {
        return jdbc.sql("""
                SELECT a.id, a.plan, a.status, a.grace_until, a.gps_vehicles, a.phone_vehicles,
                       a.stripe_customer_id, a.stripe_subscription_id, a.last_event_at
                FROM account a
                JOIN user_profile p ON p.account_id = a.id
                WHERE p.keycloak_id = :subject
                """).param("subject", subject)
                .query(SubscriptionRow.class)
                .optional()
                .map(SubscriptionRow::toSubscription);
    }

    @Override
    public Optional<String> findAdminEmail(String subject) {
        return jdbc.sql("SELECT email FROM user_profile WHERE keycloak_id = :subject")
                .param("subject", subject)
                .query(String.class)
                .optional();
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
