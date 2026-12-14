package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ChannelAccessPort;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcChannelAccessAdapter implements ChannelAccessPort {
    private final JdbcClient jdbc;

    public JdbcChannelAccessAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isAccountAdmin(String subject, UUID accountId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM user_profile
                WHERE keycloak_id = :subject AND account_id = :accountId AND role = 'ACCOUNT_ADMIN'
                """).param("subject", subject).param("accountId", accountId)
                .query(Long.class).single() > 0;
    }
}
