package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.MainAdminPort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcMainAdminAdapter implements MainAdminPort {
    private final JdbcClient jdbc;

    public JdbcMainAdminAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean isMainAdmin(String subject) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM user_profile
                WHERE keycloak_id = :subject AND role = 'ACCOUNT_ADMIN' AND is_main_admin = TRUE
                """)
                .param("subject", subject)
                .query(Integer.class)
                .single() > 0;
    }
}
