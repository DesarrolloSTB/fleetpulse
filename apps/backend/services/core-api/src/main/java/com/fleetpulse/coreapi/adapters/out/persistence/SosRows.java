package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class SosRows {
    private static final JsonMapper JSON = new JsonMapper();

    static final String ALERT_SELECT = """
            SELECT a.id, v.account_id, a.vehicle_id, v.owner_id, a.started_at,
                   COALESCE(s.sent_at, a.started_at) AS sent_at,
                   COALESCE(s.received_at, s.raised_at, a.started_at) AS received_at,
                   a.closed_at,
                   CAST(s.position AS TEXT) AS position_json,
                   s.attend_note, s.attended_by,
                   (s.published_at IS NOT NULL) AS published,
                   (s.contact_notified_at IS NOT NULL) AS contact_notified
            FROM alert a
            JOIN vehicle v ON v.id = a.vehicle_id
            LEFT JOIN sos_event s ON s.alert_id = a.id
            """;

    private SosRows() {
    }

    static SosAlert mapAlert(ResultSet row, int index) throws SQLException {
        Double lat = null;
        Double lon = null;
        Instant positionAt = null;
        String posJson = row.getString("position_json");
        if (posJson != null && !posJson.isBlank()) {
            JsonNode tree = JSON.readTree(posJson);
            if (tree.hasNonNull("lat") && tree.hasNonNull("lon")) {
                lat = tree.get("lat").asDouble();
                lon = tree.get("lon").asDouble();
                positionAt = tree.hasNonNull("at") ? Instant.parse(tree.get("at").asString()) : null;
            }
        }
        Timestamp closed = row.getTimestamp("closed_at");
        return new SosAlert(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                row.getObject("vehicle_id", UUID.class),
                row.getObject("owner_id", UUID.class),
                row.getTimestamp("started_at").toInstant(),
                row.getTimestamp("sent_at").toInstant(),
                row.getTimestamp("received_at").toInstant(),
                closed == null ? null : closed.toInstant(),
                lat,
                lon,
                positionAt,
                row.getString("attend_note"),
                row.getObject("attended_by", UUID.class));
    }
}
