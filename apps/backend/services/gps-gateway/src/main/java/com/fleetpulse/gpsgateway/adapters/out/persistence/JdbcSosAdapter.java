package com.fleetpulse.gpsgateway.adapters.out.persistence;

import com.fleetpulse.gpsgateway.application.port.out.SaveSosPort;
import com.fleetpulse.gpsgateway.domain.position.Position;
import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Saves the SOS without {@code alert_id}: that is how core-api knows that its alert is not open yet. */
@Repository
public class JdbcSosAdapter implements SaveSosPort {
    private static final Logger log = LoggerFactory.getLogger(JdbcSosAdapter.class);
    private final JdbcClient jdbc;

    public JdbcSosAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void save(UUID vehicleId, PhoneSos sos) {
        int saved = jdbc.sql("""
                INSERT INTO sos_event (vehicle_id, client_id, source, sent_at, position)
                VALUES (:vehicleId, :clientId, 'APP', :sentAt, CAST(:position AS jsonb))
                ON CONFLICT (vehicle_id, client_id) WHERE client_id IS NOT NULL DO NOTHING
                """)
                .param("vehicleId", vehicleId)
                .param("clientId", sos.clientId())
                .param("sentAt", Timestamp.from(sos.sentAt()))
                .param("position", json(sos.position()), Types.VARCHAR)
                .update();
        if (saved == 1) {
            log.info("Phone SOS saved");
        }
    }

    @Override
    public void savePanicButton(UUID vehicleId, Instant pressedAt, @Nullable Position position) {
        int saved = jdbc.sql("""
                INSERT INTO sos_event (vehicle_id, source, sent_at, position)
                SELECT v.id, 'GT06', p.at, CAST(:position AS jsonb)
                FROM vehicle v CROSS JOIN (SELECT CAST(:pressedAt AS timestamptz) AS at) p
                WHERE v.id = :vehicleId AND NOT EXISTS (
                    SELECT FROM sos_event s LEFT JOIN alert a ON a.id = s.alert_id
                    WHERE s.vehicle_id = v.id AND s.source = 'GT06' AND (s.sent_at = p.at
                        OR (a.closed_at IS NULL AND s.sent_at BETWEEN p.at - INTERVAL '5 minutes' AND p.at)))
                """)
                .param("vehicleId", vehicleId)
                .param("pressedAt", Timestamp.from(pressedAt))
                .param("position", json(position), Types.VARCHAR)
                .update();
        if (saved == 1) {
            log.info("Panic button SOS saved");
        }
    }

    private static @Nullable String json(@Nullable Position position) {
        return position == null ? null
                : "{\"lat\":" + position.lat() + ",\"lon\":" + position.lon()
                        + ",\"at\":\"" + position.recordedAt() + "\"}";
    }
}
