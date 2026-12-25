package com.fleetpulse.gpsgateway.adapters.out.persistence;

import com.fleetpulse.gpsgateway.application.port.out.SaveSosPort;
import com.fleetpulse.gpsgateway.domain.position.Position;
import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.UUID;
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
        Position position = sos.position();
        String json = position == null ? null
                : "{\"lat\":" + position.lat() + ",\"lon\":" + position.lon()
                        + ",\"at\":\"" + position.recordedAt() + "\"}";
        int saved = jdbc.sql("""
                INSERT INTO sos_event (vehicle_id, client_id, source, sent_at, position)
                VALUES (:vehicleId, :clientId, 'APP', :sentAt, CAST(:position AS jsonb))
                ON CONFLICT (vehicle_id, client_id) WHERE client_id IS NOT NULL DO NOTHING
                """)
                .param("vehicleId", vehicleId)
                .param("clientId", sos.clientId())
                .param("sentAt", Timestamp.from(sos.sentAt()))
                .param("position", json, Types.VARCHAR)
                .update();
        if (saved == 1) {
            log.info("Phone SOS saved");
        }
    }
}
