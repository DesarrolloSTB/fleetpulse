package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcAccountAdapter implements AccountPort {
    private final JdbcClient jdbc;

    public JdbcAccountAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Account> findBySubject(String subject) {
        return jdbc.sql("""
                SELECT a.id, a.plan, a.status, a.phone_vehicles, a.gps_vehicles
                FROM user_profile p
                JOIN account a ON a.id = p.account_id
                WHERE p.keycloak_id = :subject
                """).param("subject", subject)
                .query((row, n) -> new Account(
                        row.getObject("id", UUID.class),
                        Plan.valueOf(row.getString("plan")),
                        AccountStatus.valueOf(row.getString("status")),
                        row.getInt("phone_vehicles"),
                        row.getInt("gps_vehicles")))
                .optional();
    }
}
