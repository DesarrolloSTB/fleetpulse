package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcShareLinkAdapter implements ShareLinkPort {
    private final JdbcClient jdbc;

    public JdbcShareLinkAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** A TRIP link shows the trip's vehicle; a VEHICLE link shows its own vehicle. */
    @Override
    public Optional<ShareLink> findByToken(String token) {
        return jdbc.sql("""
                SELECT l.kind, v.id AS vehicle_id, v.plate, t.status AS trip_status,
                       l.expires_at, l.revoked
                FROM share_link l
                LEFT JOIN trip t ON t.id = l.trip_id
                JOIN vehicle v ON v.id = COALESCE(l.vehicle_id, t.vehicle_id)
                WHERE l.token = :token
                """).param("token", token).query(LinkRow.class).optional()
                .map(row -> new ShareLink(row.kind(), row.vehicleId(), row.plate(), row.tripStatus(),
                        row.expiresAt().toInstant(), row.revoked()));
    }

    record LinkRow(String kind, UUID vehicleId, String plate, String tripStatus,
                   OffsetDateTime expiresAt, boolean revoked) {
    }
}
