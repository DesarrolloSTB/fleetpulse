package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcUserProfileAdapter implements UserProfilePort {
    private final JdbcClient jdbc;

    public JdbcUserProfileAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<UserProfile> findBySubject(String subject) {
        return jdbc.sql("""
                SELECT p.id, p.account_id, p.name, p.role, a.plan, a.status, a.name AS account_name,
                       %s
                FROM user_profile p
                JOIN account a ON a.id = p.account_id
                WHERE p.keycloak_id = :subject
                """.formatted(PermissionColumns.SELECT)).param("subject", subject)
                .query((row, n) -> new UserProfile(
                        row.getObject("id", UUID.class),
                        row.getObject("account_id", UUID.class),
                        row.getString("name"),
                        row.getString("role"),
                        Plan.valueOf(row.getString("plan")),
                        AccountStatus.valueOf(row.getString("status")),
                        PermissionColumns.read(row),
                        row.getString("account_name")))
                .optional();
    }
}
