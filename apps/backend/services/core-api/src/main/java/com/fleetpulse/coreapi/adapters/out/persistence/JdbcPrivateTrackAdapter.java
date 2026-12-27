package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.PrivateTrackPort;
import com.fleetpulse.coreapi.domain.tracking.PrivateTrack;
import com.fleetpulse.coreapi.domain.trip.RouteStatus;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcPrivateTrackAdapter implements PrivateTrackPort {
    /** The open trips of a vehicle. The first one with a status is the one of now, or the next one. */
    static final String OPEN_ROUTES = "FROM trip_route r JOIN trip t ON t.id = r.trip_id AND t.status <> 'ENDED'";

    private final JdbcClient jdbc;

    JdbcPrivateTrackAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public PrivateTrack find(UUID vehicleId) {
        return jdbc.sql("""
                SELECT d.name AS driver_name, d.phone AS driver_phone,
                       (SELECT MAX(r.started_at) %1$s WHERE t.vehicle_id = v.id AND r.status = 'ACTIVE') AS started_at,
                       EXISTS (SELECT 1 %1$s WHERE t.vehicle_id = v.id AND r.status = 'PLANNED') AS has_next,
                       (SELECT MAX(a.started_at) FROM alert a
                        WHERE a.vehicle_id = v.id AND a.type = 'SOS' AND a.closed_at IS NULL) AS sos_at
                FROM vehicle v LEFT JOIN user_profile d ON d.id = v.driver_id
                WHERE v.id = :vehicle
                """.formatted(OPEN_ROUTES)).param("vehicle", vehicleId)
                .query((row, index) -> new PrivateTrack(row.getString("driver_name"), row.getString("driver_phone"),
                        instant(row.getObject("started_at", OffsetDateTime.class)), row.getBoolean("has_next"),
                        instant(row.getObject("sos_at", OffsetDateTime.class)))).single();
    }

    @Override
    public Optional<String> route(UUID vehicleId, RouteStatus status) {
        return jdbc.sql("SELECT CAST(r.planned_geometry AS text) " + OPEN_ROUTES + """

                WHERE t.vehicle_id = :vehicle AND r.status = :status ORDER BY t.created_at, r.position LIMIT 1
                """).param("vehicle", vehicleId).param("status", status.name()).query(String.class).optional();
    }

    private static @Nullable Instant instant(@Nullable OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }
}
