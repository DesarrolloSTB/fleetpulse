package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import com.fleetpulse.coreapi.domain.sos.SosCall;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSosPhoneAdapter implements SosPhonePort {
    private final JdbcClient jdbc;

    public JdbcSosPhoneAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void register(String subject, String phoneId) {
        jdbc.sql("""
                INSERT INTO sos_phone (id, user_id) SELECT :phone, id FROM user_profile WHERE keycloak_id = :subject
                ON CONFLICT (id) DO UPDATE SET user_id = EXCLUDED.user_id
                """).param("phone", phoneId).param("subject", subject).update();
    }

    @Override
    public void forget(String phoneId) {
        jdbc.sql("DELETE FROM sos_phone WHERE id = :phone").param("phone", phoneId).update();
    }

    /** In a Personal account the person in the vehicle is the admin, so nobody rings. */
    @Override
    public List<SosCall> findPending(int limit) {
        return jdbc.sql("""
                SELECT s.alert_id, v.id AS vehicle_id, v.plate, al.closed_at IS NULL AS open,
                       ARRAY(SELECT p.id FROM sos_phone p JOIN user_profile u ON u.id = p.user_id
                             WHERE u.account_id = v.account_id
                               AND (u.role = 'ACCOUNT_ADMIN' OR u.id IN (SELECT user_id FROM vehicle_owner WHERE vehicle_id = v.id))) AS phones
                FROM sos_event s
                JOIN alert al ON al.id = s.alert_id
                JOIN vehicle v ON v.id = s.vehicle_id
                JOIN account a ON a.id = v.account_id
                WHERE a.plan IN ('FLEET', 'BUSINESS')
                  AND ((al.closed_at IS NULL AND s.phones_rang_at IS NULL
                        AND s.received_at > NOW() - INTERVAL '10 minutes')
                    OR (al.closed_at > NOW() - INTERVAL '10 minutes' AND s.phones_rang_at IS NOT NULL
                        AND s.phones_cleared_at IS NULL))
                ORDER BY s.received_at
                LIMIT :limit
                """).param("limit", limit).query(JdbcSosPhoneAdapter::call).list();
    }

    @Override
    public void markSent(SosCall call) {
        String column = call.open() ? "phones_rang_at" : "phones_cleared_at";
        jdbc.sql("UPDATE sos_event SET " + column + " = NOW() WHERE alert_id = :alert")
                .param("alert", call.alertId()).update();
    }

    private static SosCall call(ResultSet row, int index) throws SQLException {
        return new SosCall(row.getObject("alert_id", UUID.class), row.getObject("vehicle_id", UUID.class),
                row.getString("plate"), row.getBoolean("open"), List.of((String[]) row.getArray("phones").getArray()));
    }
}
