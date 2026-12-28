package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.SavedSos;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import com.fleetpulse.coreapi.domain.sos.VehicleSosContext;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcSosAdapter implements SosRepositoryPort {
    private final JdbcClient jdbc;

    public JdbcSosAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<VehicleSosContext> findVehicleContext(String subject, UUID vehicleId) {
        return jdbc.sql("""
                SELECT p.id AS caller_user_id, p.account_id, p.role AS caller_role, a.plan AS account_plan,
                       v.id AS vehicle_id, v.driver_id, v.owner_id, v.plate
                FROM user_profile p
                JOIN account a ON a.id = p.account_id
                JOIN vehicle v ON v.account_id = p.account_id
                WHERE p.keycloak_id = :subject AND v.id = :vehicleId AND v.state = 'ACTIVE'
                """)
                .param("subject", subject)
                .param("vehicleId", vehicleId)
                .query((row, n) -> new VehicleSosContext(
                        row.getObject("caller_user_id", UUID.class),
                        row.getObject("account_id", UUID.class),
                        row.getString("caller_role"),
                        Plan.valueOf(row.getString("account_plan")),
                        row.getObject("vehicle_id", UUID.class),
                        row.getObject("driver_id", UUID.class),
                        row.getObject("owner_id", UUID.class),
                        row.getString("plate")))
                .optional();
    }

    @Override
    public Optional<SavedSos> findByClientId(UUID vehicleId, UUID clientId) {
        return jdbc.sql(SosRows.ALERT_SELECT + " WHERE s.vehicle_id = :vehicleId AND s.client_id = :clientId")
                .param("vehicleId", vehicleId)
                .param("clientId", clientId)
                .query(this::mapSavedSos)
                .optional();
    }

    @Override
    @Transactional
    public SavedSos saveSos(UUID accountId, UUID vehicleId, @Nullable UUID clientId,
                            @Nullable Double lat, @Nullable Double lon, @Nullable Instant positionAt,
                            Instant sentAt, Instant receivedAt) {
        UUID alertId = UUID.randomUUID();
        UUID sosId = UUID.randomUUID();
        String positionJson = lat == null || lon == null ? null
                : "{\"lat\":" + lat + ",\"lon\":" + lon + ",\"at\":\"" + positionAt + "\"}";

        jdbc.sql("""
                INSERT INTO alert (id, vehicle_id, type, value, started_at)
                VALUES (:id, :vehicleId, 'SOS', NULL, :startedAt)
                """)
                .param("id", alertId)
                .param("vehicleId", vehicleId)
                .param("startedAt", Timestamp.from(sentAt))
                .update();

        int inserted = jdbc.sql("""
                INSERT INTO sos_event (id, alert_id, vehicle_id, client_id, source, raised_at, sent_at, received_at, position)
                VALUES (:id, :alertId, :vehicleId, :clientId, 'APP', :raisedAt, :sentAt, :receivedAt, CAST(:position AS jsonb))
                ON CONFLICT (vehicle_id, client_id) WHERE client_id IS NOT NULL DO NOTHING
                """)
                .param("id", sosId)
                .param("alertId", alertId)
                .param("vehicleId", vehicleId)
                .param("clientId", clientId)
                .param("raisedAt", Timestamp.from(receivedAt))
                .param("sentAt", Timestamp.from(sentAt))
                .param("receivedAt", Timestamp.from(receivedAt))
                .param("position", positionJson, Types.VARCHAR)
                .update();

        if (inserted == 0 && clientId != null) {
            jdbc.sql("DELETE FROM alert WHERE id = :id").param("id", alertId).update();
            return findByClientId(vehicleId, clientId).orElseThrow();
        }
        saveSosEvent(alertId);

        UUID ownerId = jdbc.sql("SELECT owner_id FROM vehicle WHERE id = :id")
                .param("id", vehicleId).query(UUID.class).optional().orElse(null);
        return new SavedSos(new SosAlert(alertId, accountId, vehicleId, ownerId,
                sentAt, sentAt, receivedAt, null, lat, lon, positionAt, null, null), true, false, false);
    }

    @Override
    @Transactional
    public int openWaitingSos(int limit) {
        List<UUID> opened = jdbc.sql("""
                WITH due AS (
                    SELECT id, vehicle_id, source, sent_at, gen_random_uuid() AS alert_id
                    FROM sos_event
                    WHERE alert_id IS NULL
                    ORDER BY received_at
                    LIMIT :limit
                    FOR UPDATE SKIP LOCKED
                ), opened AS (
                    INSERT INTO alert (id, vehicle_id, type, value, started_at)
                    SELECT alert_id, vehicle_id, 'SOS', CASE source WHEN 'GT06' THEN 'Panic button of the vehicle' END, sent_at
                    FROM due
                )
                UPDATE sos_event s SET alert_id = due.alert_id
                FROM due WHERE s.id = due.id
                RETURNING s.alert_id
                """)
                .param("limit", limit)
                .query(UUID.class).list();
        opened.forEach(this::saveSosEvent);
        return opened.size();
    }

    /** A Personal account has no event: its emergency contact gets an email (FTW-186). */
    private void saveSosEvent(UUID alertId) {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                SELECT 'SosRaised', v.account_id,
                       jsonb_build_object('alertId', s.alert_id, 'vehicleId', v.id, 'plate', v.plate,
                                          'raisedAt', s.sent_at, 'position', s.position, 'recipients',
                """ + AlertRecipients.SQL + """
                       )
                FROM sos_event s
                JOIN vehicle v ON v.id = s.vehicle_id
                JOIN account a ON a.id = v.account_id
                WHERE s.alert_id = :alertId AND a.plan IN ('FLEET', 'BUSINESS')
                """)
                .param("alertId", alertId).update();
    }

    @Override
    public Optional<UUID> findAdminUserId(String subject, UUID accountId) {
        return jdbc.sql("""
                SELECT id FROM user_profile
                WHERE keycloak_id = :subject AND account_id = :accountId AND role = 'ACCOUNT_ADMIN'
                """)
                .param("subject", subject)
                .param("accountId", accountId)
                .query(UUID.class)
                .optional();
    }

    @Override
    public Optional<SosAlert> findAlertInAccount(UUID accountId, UUID alertId) {
        return jdbc.sql(SosRows.ALERT_SELECT + " WHERE a.id = :alertId AND v.account_id = :accountId AND a.type = 'SOS'")
                .param("alertId", alertId)
                .param("accountId", accountId)
                .query(SosRows::mapAlert)
                .optional();
    }

    @Override
    @Transactional
    public Optional<SosAlert> attendAlert(UUID accountId, UUID alertId, UUID attendedByUserId,
                                          String note, Instant attendedAt) {
        int updated = jdbc.sql("""
                UPDATE alert a
                SET closed_at = :closedAt
                FROM vehicle v
                WHERE a.id = :alertId AND v.id = a.vehicle_id AND v.account_id = :accountId
                  AND a.type = 'SOS' AND a.closed_at IS NULL
                """)
                .param("closedAt", Timestamp.from(attendedAt))
                .param("alertId", alertId)
                .param("accountId", accountId)
                .update();
        if (updated == 0) {
            return Optional.empty();
        }
        jdbc.sql("""
                UPDATE sos_event
                SET attended_by = :attendedBy, attended_at = :attendedAt, attend_note = :note
                WHERE alert_id = :alertId
                """)
                .param("attendedBy", attendedByUserId)
                .param("attendedAt", Timestamp.from(attendedAt))
                .param("note", note)
                .param("alertId", alertId)
                .update();
        return findAlertInAccount(accountId, alertId);
    }

    private SavedSos mapSavedSos(ResultSet row, int index) throws SQLException {
        return new SavedSos(SosRows.mapAlert(row, index), false,
                row.getBoolean("published"), row.getBoolean("contact_notified"));
    }
}
