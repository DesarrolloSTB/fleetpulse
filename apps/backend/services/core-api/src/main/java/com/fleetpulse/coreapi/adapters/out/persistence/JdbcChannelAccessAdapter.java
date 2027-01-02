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

    @Override
    public boolean isVehicleOwner(String subject, UUID vehicleId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM vehicle v
                JOIN vehicle_owner o ON o.vehicle_id = v.id
                JOIN user_profile p ON p.id = o.user_id AND p.account_id = v.account_id
                WHERE v.id = :vehicleId AND v.state = 'ACTIVE' AND p.keycloak_id = :subject AND p.role = 'VEHICLE_OWNER'
                """).param("vehicleId", vehicleId).param("subject", subject)
                .query(Long.class).single() > 0;
    }
}
