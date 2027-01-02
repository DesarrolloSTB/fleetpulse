package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SosPhonePort;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.PhoneAlert;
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

    /** In a Personal account the person in the vehicle is the admin, so an SOS does not ring. An SOS can arrive late. */
    @Override
    public List<PhoneAlert> findPending(int limit) {
        return jdbc.sql("""
                SELECT al.id, al.type, v.id AS vehicle_id, v.plate, v.watch, al.closed_at IS NULL AS open,
                       ARRAY(SELECT p.id FROM sos_phone p JOIN user_profile u ON u.id = p.user_id
                             WHERE u.account_id = v.account_id
                               AND (u.role = 'ACCOUNT_ADMIN' OR u.id IN (SELECT user_id FROM vehicle_owner WHERE vehicle_id = v.id))) AS phones
                FROM alert al
                LEFT JOIN sos_event s ON s.alert_id = al.id
                JOIN vehicle v ON v.id = al.vehicle_id
                JOIN account a ON a.id = v.account_id
                WHERE al.type IN ('SOS', 'POWER_CUT', 'ENGINE_ON', 'MOVED') AND al.phones_cleared_at IS NULL
                  AND (al.type <> 'SOS' OR a.plan IN ('FLEET', 'BUSINESS'))
                  AND ((al.closed_at IS NULL AND al.phones_rang_at IS NULL
                        AND COALESCE(s.received_at, al.started_at) > NOW() - INTERVAL '10 minutes')
                    OR (al.closed_at > NOW() - INTERVAL '10 minutes' AND al.phones_rang_at IS NOT NULL))
                ORDER BY al.type <> 'SOS', al.started_at
                LIMIT :limit
                """).param("limit", limit).query(JdbcSosPhoneAdapter::alert).list();
    }

    @Override
    public void markSent(PhoneAlert alert) {
        String column = alert.open() ? "phones_rang_at" : "phones_cleared_at";
        jdbc.sql("UPDATE alert SET " + column + " = NOW() WHERE id = :alert").param("alert", alert.alertId()).update();
    }

    private static PhoneAlert alert(ResultSet row, int index) throws SQLException {
        return new PhoneAlert(row.getObject("id", UUID.class), AlertType.valueOf(row.getString("type")),
                row.getObject("vehicle_id", UUID.class), row.getString("plate"), row.getBoolean("watch"),
                row.getBoolean("open"), List.of((String[]) row.getArray("phones").getArray()));
    }
}
