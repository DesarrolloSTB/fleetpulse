package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.usecase.ManageVehicleShareLinksUseCase.ShareLinkRejected;
import com.fleetpulse.coreapi.domain.tracking.ShareLink;
import com.fleetpulse.coreapi.domain.tracking.VehicleShareLink;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcShareLinkAdapter implements ShareLinkPort {
    private static final String KIND_VEHICLE = "VEHICLE";

    private final JdbcClient jdbc;

    public JdbcShareLinkAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * A VEHICLE link shows its own vehicle. A TRIP link shows one route of its customer: the active one, or else the next
     * one, or else the last arrival of the last 24 hours. Without a route it is over, like the trip.
     */
    @Override
    public Optional<ShareLink> findByToken(String token) {
        return jdbc.sql("""
                SELECT l.kind, v.id AS vehicle_id, v.plate, v.type AS vehicle_type, l.expires_at, l.revoked,
                       r.started_at, r.arrived_at,
                       CASE WHEN l.kind = 'TRIP' AND (t.status = 'ENDED' OR r.id IS NULL
                            OR r.status = 'ARRIVED' AND r.arrived_at <= now() - interval '1' day) THEN 'ENDED'
                            ELSE r.status END AS trip_status,
                       CASE WHEN r.status = 'ACTIVE' THEN CAST(r.planned_geometry AS text) END AS active_route
                FROM share_link l
                LEFT JOIN trip t ON t.id = l.trip_id
                LEFT JOIN trip_route r ON r.id = (
                    SELECT c.id FROM trip_route c
                    WHERE c.trip_id = l.trip_id AND c.customer_id = l.customer_id AND c.status <> 'CANCELED'
                    ORDER BY CASE c.status WHEN 'ACTIVE' THEN 0 WHEN 'PLANNED' THEN 1 ELSE 2 END,
                             CASE WHEN c.status = 'ARRIVED' THEN -c.position ELSE c.position END
                    LIMIT 1)
                JOIN vehicle v ON v.id = COALESCE(l.vehicle_id, t.vehicle_id)
                WHERE l.token = :token
                """).param("token", token).query(LinkRow.class).optional()
                .map(row -> new ShareLink(row.kind(), row.vehicleId(), row.plate(), VehicleType.valueOf(row.vehicleType()),
                        row.tripStatus(), row.expiresAt().toInstant(), row.revoked(), instant(row.startedAt()),
                        instant(row.arrivedAt()), row.activeRoute()));
    }

    @Override
    @Transactional
    public VehicleShareLink save(UUID vehicleId, String token, Instant expiresAt, @Nullable UUID createdBy) {
        UUID id = UUID.randomUUID();
        OffsetDateTime expires = OffsetDateTime.ofInstant(expiresAt, ZoneOffset.UTC);
        if (createdBy == null) {
            jdbc.sql("""
                    INSERT INTO share_link (id, token, kind, trip_id, vehicle_id, created_by, expires_at, revoked)
                    VALUES (:id, :token, 'VEHICLE', NULL, :vehicleId, NULL, :expiresAt, FALSE)
                    """)
                    .param("id", id)
                    .param("token", token)
                    .param("vehicleId", vehicleId)
                    .param("expiresAt", expires)
                    .update();
            return new VehicleShareLink(id, token, KIND_VEHICLE, vehicleId, expiresAt, false);
        }
        // Lock user_profile before vehicle (matching directory/registry order) so concurrent
        // reassignment or permission removal cannot leave a newly created link active.
        jdbc.sql("SELECT id FROM user_profile WHERE id = :createdBy FOR UPDATE")
                .param("createdBy", createdBy).query(UUID.class).optional();
        jdbc.sql("SELECT id FROM vehicle WHERE id = :vehicleId FOR UPDATE")
                .param("vehicleId", vehicleId).query(UUID.class).optional();
        int inserted = jdbc.sql("""
                INSERT INTO share_link (id, token, kind, trip_id, vehicle_id, created_by, expires_at, revoked)
                SELECT :id, :token, 'VEHICLE', NULL, v.id, u.id, :expiresAt, FALSE
                FROM vehicle v
                JOIN user_profile u ON u.id = :createdBy
                WHERE v.id = :vehicleId
                  AND v.state = 'ACTIVE'
                  AND v.account_id = u.account_id
                  AND (
                      u.role = 'ACCOUNT_ADMIN'
                      OR (
                          u.role IN ('DRIVER', 'VEHICLE_OWNER')
                          AND u.can_share_links = TRUE
                          AND (
                              (u.role = 'DRIVER' AND v.driver_id = u.id)
                              OR (u.role = 'VEHICLE_OWNER' AND v.owner_id = u.id)
                          )
                      )
                  )
                """)
                .param("id", id)
                .param("token", token)
                .param("vehicleId", vehicleId)
                .param("createdBy", createdBy)
                .param("expiresAt", expires)
                .update();
        if (inserted == 0) {
            throw new ShareLinkRejected(ShareLinkRejected.Reason.SHARE_LINKS_NOT_ALLOWED);
        }
        return new VehicleShareLink(id, token, KIND_VEHICLE, vehicleId, expiresAt, false);
    }

    @Override
    public int revokeIneligibleVehicleLinks(UUID accountId) {
        return jdbc.sql("""
                UPDATE share_link l
                SET revoked = TRUE
                WHERE l.kind = 'VEHICLE'
                  AND l.revoked = FALSE
                  AND l.created_by IS NOT NULL
                  AND EXISTS (
                      SELECT 1
                      FROM vehicle v
                      JOIN user_profile u ON u.id = l.created_by
                      WHERE v.id = l.vehicle_id
                        AND v.account_id = :accountId
                        AND u.account_id = :accountId
                        AND u.role IN ('DRIVER', 'VEHICLE_OWNER')
                        AND (
                            u.can_share_links = FALSE
                            OR (u.role = 'DRIVER' AND (v.driver_id IS NULL OR v.driver_id <> u.id))
                            OR (u.role = 'VEHICLE_OWNER' AND (v.owner_id IS NULL OR v.owner_id <> u.id))
                        )
                  )
                """)
                .param("accountId", accountId)
                .update();
    }

    @Override
    public int revokeByCreatorBeforeDelete(UUID accountId, UUID userId) {
        return jdbc.sql("""
                UPDATE share_link l
                SET revoked = TRUE
                WHERE l.kind = 'VEHICLE'
                  AND l.revoked = FALSE
                  AND l.created_by = :userId
                  AND EXISTS (
                      SELECT 1
                      FROM user_profile u
                      JOIN vehicle v ON v.id = l.vehicle_id
                      WHERE u.id = :userId
                        AND u.account_id = :accountId
                        AND v.account_id = :accountId
                        AND u.role IN ('DRIVER', 'VEHICLE_OWNER')
                  )
                """)
                .param("accountId", accountId)
                .param("userId", userId)
                .update();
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

    private static @Nullable Instant instant(@Nullable OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }

    record LinkRow(String kind, UUID vehicleId, String plate, String vehicleType, String tripStatus,
                   OffsetDateTime expiresAt, boolean revoked, @Nullable OffsetDateTime startedAt,
                   @Nullable OffsetDateTime arrivedAt, @Nullable String activeRoute) {
    }

    record VehicleLinkRow(UUID id, String token, String kind, UUID vehicleId,
                          OffsetDateTime expiresAt, boolean revoked) {
    }
}
