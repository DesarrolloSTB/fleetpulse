package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SignupPort;
import com.fleetpulse.coreapi.domain.account.PendingAccountUser;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcSignupAdapter implements SignupPort {
    private static final System.Logger LOG = System.getLogger(JdbcSignupAdapter.class.getName());

    private final JdbcClient jdbc;

    private final ApplicationEventPublisher events;

    public JdbcSignupAdapter(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.events = events;
        this.jdbc = jdbc;
    }

    @Override
    public boolean emailExists(String email) {
        return jdbc.sql("SELECT COUNT(*) FROM user_profile WHERE LOWER(email) = LOWER(:email)")
                .param("email", email)
                .query(Integer.class)
                .single() > 0;
    }

    @Override
    @Transactional
    public UUID createPendingAccount(SignupCommand command, String keycloakUserId) {
        UUID accountId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO account (id, name, plan, status, gps_vehicles, phone_vehicles, contact_phone, city)
                VALUES (:id, :name, :plan, 'PENDING_PAYMENT', :gpsVehicles, :phoneVehicles, :contactPhone, :city)
                """)
                .param("id", accountId)
                .param("name", command.accountName())
                .param("plan", command.plan().name())
                .param("gpsVehicles", command.gpsVehicles())
                .param("phoneVehicles", command.phoneVehicles())
                .param("contactPhone", command.contactPhone())
                .param("city", command.city())
                .update();
        jdbc.sql("""
                INSERT INTO user_profile (id, account_id, keycloak_id, role, name, email,
                                          is_main_admin, can_stop_engine, can_share_links)
                VALUES (:id, :accountId, :keycloakId, 'ACCOUNT_ADMIN', :name, :email, TRUE, FALSE, TRUE)
                """)
                .param("id", userId)
                .param("accountId", accountId)
                .param("keycloakId", keycloakUserId)
                .param("name", command.adminName())
                .param("email", command.email())
                .update();
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                VALUES ('AccountSignedUp', :accountId, jsonb_build_object('accountId', :accountId, 'plan', :plan))
                """)
                .param("accountId", accountId)
                .param("plan", command.plan().name())
                .update();
        events.publishEvent(AuditEvent.of(accountId, keycloakUserId, AuditEvent.Action.USER_CREATED, userId));
        return accountId;
    }

    @Override
    public List<PendingAccountUser> findPendingOlderThan(Instant cutoff) {
        return jdbc.sql("""
                SELECT a.id AS account_id, p.keycloak_id
                FROM account a
                JOIN user_profile p ON p.account_id = a.id
                WHERE a.status = 'PENDING_PAYMENT'
                  AND a.created_at < :cutoff
                """)
                .param("cutoff", Timestamp.from(cutoff))
                .query((row, n) -> new PendingAccountUser(
                        row.getObject("account_id", UUID.class),
                        row.getString("keycloak_id")))
                .list();
    }

    @Override
    @Transactional
    public boolean purgePendingAccount(UUID accountId, Runnable beforeCommit) {
        if (jdbc.sql("SELECT id FROM account WHERE id = :id AND status = 'PENDING_PAYMENT' FOR UPDATE")
                .param("id", accountId)
                .query(UUID.class)
                .optional()
                .isEmpty()) {
            return false;
        }
        boolean hasPayments = Boolean.TRUE.equals(jdbc.sql(
                "SELECT EXISTS(SELECT 1 FROM payment WHERE account_id = :id)")
                .param("id", accountId)
                .query(Boolean.class)
                .single());
        if (hasPayments) {
            LOG.log(System.Logger.Level.WARNING, "Skipping purge for account with payments account=" + accountId);
            return false;
        }
        jdbc.sql("DELETE FROM account WHERE id = :id")
                .param("id", accountId)
                .update();
        beforeCommit.run();
        return true;
    }

    @Override
    @Transactional
    public void deleteAccount(UUID accountId) {
        jdbc.sql("DELETE FROM account WHERE id = :id")
                .param("id", accountId)
                .update();
    }
}
