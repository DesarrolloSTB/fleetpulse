package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SosNoticePort;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcSosNoticeAdapter implements SosNoticePort {

    private final JdbcClient jdbc;

    public JdbcSosNoticeAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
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
                           v.account_id, v.owner_id, v.plate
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
                               'recipients',
                """ + AlertRecipients.SQL + """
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
    public void markContactNotified(UUID alertId, Instant notifiedAt) {
        jdbc.sql("UPDATE sos_event SET contact_notified_at = :at WHERE alert_id = :alertId AND contact_notified_at IS NULL")
                .param("at", Timestamp.from(notifiedAt))
                .param("alertId", alertId)
                .update();
    }
}
