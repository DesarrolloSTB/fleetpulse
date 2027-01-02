package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.WatchPort;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcWatchAdapter implements WatchPort {
    private final JdbcClient jdbc;

    public JdbcWatchAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Turning it on again keeps the first hour. */
    @Override
    public boolean save(String subject, UUID vehicleId, boolean on) {
        return jdbc.sql("""
                UPDATE vehicle v
                SET watch = :on, watch_armed = v.watch_armed AND :on,
                    watch_since = CASE WHEN :on THEN COALESCE(v.watch_since, NOW()) END
                FROM user_profile p
                WHERE v.id = :vehicle AND v.state = 'ACTIVE' AND p.keycloak_id = :subject AND p.account_id = v.account_id
                  AND (p.role = 'ACCOUNT_ADMIN' OR (p.role = 'VEHICLE_OWNER' AND v.id IN (SELECT vehicle_id FROM vehicle_owner WHERE user_id = p.id)))
                  AND EXISTS (SELECT 1 FROM gps_device d WHERE d.vehicle_id = v.id AND d.type = 'GT06')
                """).param("on", on).param("vehicle", vehicleId).param("subject", subject).update() == 1;
    }
}
