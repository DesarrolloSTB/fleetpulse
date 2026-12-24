package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcShareLinkAdapter implements ShareLinkPort {
    private static final String KIND_VEHICLE = "VEHICLE";

    private final JdbcClient jdbc;

    public JdbcShareLinkAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A TRIP link shows the trip's vehicle; a VEHICLE link shows its own vehicle. */
    @Override
    public Optional<ShareLink> findByToken(String token) {
        return jdbc.sql("""
                SELECT l.kind, v.id AS vehicle_id, v.plate, t.status AS trip_status,
                       l.expires_at, l.revoked, t.arrived_at,
                       CASE WHEN t.status = 'ACTIVE' THEN CAST(t.planned_geometry AS text) END AS active_route
                FROM share_link l
                LEFT JOIN trip t ON t.id = l.trip_id
                JOIN vehicle v ON v.id = COALESCE(l.vehicle_id, t.vehicle_id)
                WHERE l.token = :token
                """).param("token", token).query(LinkRow.class).optional()
                .map(row -> new ShareLink(row.kind(), row.vehicleId(), row.plate(), row.tripStatus(),
                        row.expiresAt().toInstant(), row.revoked(),
                        row.arrivedAt() == null ? null : row.arrivedAt().toInstant(), row.activeRoute()));
    }

    @Override
    public VehicleShareLink save(UUID vehicleId, String token, Instant expiresAt) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO share_link (id, token, kind, trip_id, vehicle_id, expires_at, revoked)
                VALUES (:id, :token, 'VEHICLE', NULL, :vehicleId, :expiresAt, FALSE)
                """)
                .param("id", id)
                .param("token", token)
                .param("vehicleId", vehicleId)
                .param("expiresAt", OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC))
                .update();
        return new VehicleShareLink(id, token, KIND_VEHICLE, vehicleId, expiresAt, false);
    }

    @Override
    public List<VehicleShareLink> listActiveByVehicle(UUID vehicleId, Instant now) {
        return jdbc.sql("""
                SELECT id, token, kind, vehicle_id, expires_at, revoked
                FROM share_link
                WHERE vehicle_id = :vehicleId
                  AND kind = 'VEHICLE'
                  AND revoked = FALSE
                  AND expires_at > :now
                ORDER BY expires_at DESC
                """)
                .param("vehicleId", vehicleId)
                .param("now", OffsetDateTime.ofInstant(now, ZoneOffset.UTC))
                .query(VehicleLinkRow.class)
                .list()
                .stream()
                .map(row -> new VehicleShareLink(
                        row.id(), row.token(), row.kind(), row.vehicleId(),
                        row.expiresAt().toInstant(), row.revoked()))
                .toList();
    }

    @Override
    public boolean revoke(UUID vehicleId, UUID linkId) {
        int updated = jdbc.sql("""
                UPDATE share_link
                SET revoked = TRUE
                WHERE id = :linkId AND vehicle_id = :vehicleId AND kind = 'VEHICLE' AND revoked = FALSE
                """)
                .param("linkId", linkId)
                .param("vehicleId", vehicleId)
                .update();
        return updated > 0;
    }

    record LinkRow(String kind, UUID vehicleId, String plate, String tripStatus,
                   OffsetDateTime expiresAt, boolean revoked, OffsetDateTime arrivedAt, String activeRoute) {
    }

    record VehicleLinkRow(UUID id, String token, String kind, UUID vehicleId,
                          OffsetDateTime expiresAt, boolean revoked) {
    }
}
