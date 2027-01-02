package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SosNoticePort;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSosNoticeAdapter implements SosNoticePort {
    private static final Duration EMERGENCY_LINK_TTL = Duration.ofHours(24);

    private final JdbcClient jdbc;
    private final String publicUrl;

    @Autowired
    public JdbcSosNoticeAdapter(JdbcClient jdbc, @Value("${PUBLIC_BASE_URL:http://localhost:5173}") String publicUrl) {
        this.jdbc = jdbc;
        this.publicUrl = publicUrl.replaceAll("/+$", "");
    }

    JdbcSosNoticeAdapter(JdbcClient jdbc) {
        this(jdbc, "http://localhost:5173");
    }

    @Override
    public void markPublished(UUID alertId, Instant publishedAt) {
        jdbc.sql("UPDATE sos_event SET published_at = :at WHERE alert_id = :alertId AND published_at IS NULL")
                .param("at", Timestamp.from(publishedAt))
                .param("alertId", alertId)
                .update();
    }

    @Override
    public List<SosAlert> findUndeliveredOpenSos(int limit) {
        return jdbc.sql(SosRows.ALERT_SELECT + """
                WHERE s.alert_id IS NOT NULL
                  AND s.published_at IS NULL
                  AND a.type = 'SOS'
                  AND a.closed_at IS NULL
                ORDER BY s.received_at ASC
                LIMIT :limit
                """)
                .param("limit", limit)
                .query(SosRows::mapAlert)
                .list();
    }

    @Override
    public int escalateUnattended(int limit) {
        return jdbc.sql("""
                WITH due AS (
                    SELECT s.id, s.alert_id, s.vehicle_id, s.raised_at, s.position,
                           v.account_id, v.plate,
                """ + AlertRecipients.SQL + """
                           AS recipients
                    FROM sos_event s
                    JOIN vehicle v ON v.id = s.vehicle_id
                    JOIN account a ON a.id = v.account_id
                    WHERE s.escalated = FALSE
                      AND s.alert_id IS NOT NULL
                      AND s.attended_at IS NULL
                      AND s.received_at BETWEEN NOW() - INTERVAL '24 hours' AND NOW() - INTERVAL '5 minutes'
                      AND a.plan IN ('FLEET', 'BUSINESS')
                    ORDER BY s.received_at, s.id
                    LIMIT :limit
                    FOR UPDATE OF s SKIP LOCKED
                ), escalated AS (
                    UPDATE sos_event s
                    SET escalated = TRUE
                    FROM due d
                    WHERE s.id = d.id
                    RETURNING s.id
                ), event_written AS (
                    INSERT INTO outbox_event (type, account_id, data)
                    SELECT 'SosEscalated', v.account_id,
                           jsonb_build_object(
                               'alertId', v.alert_id,
                               'vehicleId', v.vehicle_id,
                               'plate', v.plate,
                               'raisedAt', v.raised_at,
                               'position', v.position,
                               'recipients', v.recipients
                           )
                    FROM due v
                    JOIN escalated e ON e.id = v.id
                )
                SELECT COUNT(*) FROM escalated
                """)
                .param("limit", limit)
                .query(Long.class).single().intValue();
    }

    @Override
    public List<UUID> findUnnotifiedOpenPersonalSos(int limit) {
        return jdbc.sql("""
                SELECT s.alert_id
                FROM sos_event s
                JOIN alert a ON a.id = s.alert_id
                JOIN vehicle v ON v.id = a.vehicle_id
                JOIN account ac ON ac.id = v.account_id
                JOIN emergency_contact ec ON ec.account_id = ac.id
                WHERE s.alert_id IS NOT NULL
                  AND s.contact_notified_at IS NULL
                  AND s.received_at >= NOW() - INTERVAL '24 hours'
                  AND a.type = 'SOS'
                  AND a.closed_at IS NULL
                  AND ac.plan = 'PERSONAL'
                  AND ec.email LIKE '%_@_%'
                ORDER BY s.received_at ASC
                LIMIT :limit
                """)
                .param("limit", limit)
                .query(UUID.class)
                .list();
    }

    @Override
    public boolean notifyEmergencyContact(UUID alertId, String token, @Nullable UUID createdBy, Instant notifiedAt) {
        return jdbc.sql("""
                WITH claimed AS (
                    UPDATE sos_event s
                    SET contact_notified_at = :notifiedAt
                    FROM alert al
                    JOIN vehicle v ON v.id = al.vehicle_id
                    JOIN account a ON a.id = v.account_id
                    JOIN emergency_contact ec ON ec.account_id = a.id
                    WHERE s.alert_id = :alertId
                      AND al.id = s.alert_id
                      AND al.type = 'SOS'
                      AND al.closed_at IS NULL
                      AND s.contact_notified_at IS NULL
                      AND a.plan = 'PERSONAL'
                      AND ec.email LIKE '%_@_%'
                    RETURNING v.id AS vehicle_id, v.account_id, v.plate, s.sent_at, s.position, ec.email
                ), link AS (
                    INSERT INTO share_link (id, token, kind, trip_id, vehicle_id, created_by, expires_at, revoked, until_route_id)
                    SELECT gen_random_uuid(), :token, 'VEHICLE', NULL, vehicle_id, CAST(:createdBy AS uuid), :expiresAt, FALSE, NULL
                    FROM claimed
                    RETURNING vehicle_id, token
                )
                INSERT INTO outbox_event (type, account_id, data)
                SELECT 'EmergencyContactAlerted', c.account_id,
                       jsonb_build_object(
                           'plate', c.plate,
                           'raisedAt', c.sent_at,
                           'position', c.position,
                           'url', CAST(:publicUrl AS text) || '/track/' || l.token,
                           'recipients', jsonb_build_array(c.email)
                       )
                FROM claimed c
                JOIN link l ON l.vehicle_id = c.vehicle_id
                """)
                .param("notifiedAt", Timestamp.from(notifiedAt))
                .param("alertId", alertId)
                .param("token", token)
                .param("createdBy", createdBy)
                .param("expiresAt", Timestamp.from(notifiedAt.plus(EMERGENCY_LINK_TTL)))
                .param("publicUrl", publicUrl)
                .update() > 0;
    }
}
