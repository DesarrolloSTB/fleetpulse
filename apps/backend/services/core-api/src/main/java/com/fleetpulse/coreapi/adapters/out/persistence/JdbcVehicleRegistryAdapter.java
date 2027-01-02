package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ShareLinkPort;
import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.application.usecase.VehicleRegistrationRejected;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcVehicleRegistryAdapter implements VehicleRegistryPort {
    private final JdbcClient jdbc;
    private final ShareLinkPort shareLinks;

    JdbcVehicleRegistryAdapter(JdbcClient jdbc) {
        this(jdbc, new JdbcShareLinkAdapter(jdbc));
    }

    @Autowired
    public JdbcVehicleRegistryAdapter(JdbcClient jdbc, ShareLinkPort shareLinks) {
        this.jdbc = jdbc;
        this.shareLinks = shareLinks;
    }

    @Override
    public int countByAccount(UUID accountId) {
        return jdbc.sql("SELECT COUNT(*) FROM vehicle WHERE account_id = :accountId AND state = 'ACTIVE'")
                .param("accountId", accountId).query(Integer.class).single();
    }

    @Override
    public int countGpsByAccount(UUID accountId, @Nullable UUID excludeVehicleId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM vehicle v JOIN gps_device d ON d.vehicle_id = v.id
                WHERE v.account_id = :accountId AND v.state = 'ACTIVE' AND d.type <> 'PHONE'
                  AND (CAST(:excludeVehicleId AS UUID) IS NULL OR v.id <> :excludeVehicleId)
                """)
                .param("accountId", accountId).param("excludeVehicleId", excludeVehicleId, Types.OTHER)
                .query(Integer.class).single();
    }

    @Override
    public boolean plateExistsInAccount(UUID accountId, String plate, @Nullable UUID excludeVehicleId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM vehicle
                WHERE account_id = :accountId AND plate = :plate
                  AND (CAST(:excludeVehicleId AS UUID) IS NULL OR id <> :excludeVehicleId)
                """)
                .param("accountId", accountId).param("plate", plate)
                .param("excludeVehicleId", excludeVehicleId, Types.OTHER)
                .query(Integer.class).single() > 0;
    }

    @Override
    public boolean imeiExists(String imei, @Nullable UUID excludeVehicleId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM gps_device
                WHERE imei = :imei
                  AND (CAST(:excludeVehicleId AS UUID) IS NULL OR vehicle_id <> :excludeVehicleId)
                """)
                .param("imei", imei).param("excludeVehicleId", excludeVehicleId, Types.OTHER)
                .query(Integer.class).single() > 0;
    }

    @Override
    public boolean isUserOfAccount(UUID userId, UUID accountId) {
        return jdbc.sql("SELECT COUNT(*) FROM user_profile WHERE id = :userId AND account_id = :accountId")
                .param("userId", userId).param("accountId", accountId).query(Integer.class).single() > 0;
    }

    @Override
    public boolean driverHasAnotherVehicle(UUID driverId, @Nullable UUID excludeVehicleId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM vehicle
                WHERE driver_id = :driverId AND state = 'ACTIVE'
                  AND (CAST(:excludeVehicleId AS UUID) IS NULL OR id <> :excludeVehicleId)
                """)
                .param("driverId", driverId).param("excludeVehicleId", excludeVehicleId, Types.OTHER)
                .query(Integer.class).single() > 0;
    }

    private void lockAndEnsureSingleVehicle(@Nullable UUID driverId, @Nullable UUID excludeVehicleId) {
        if (driverId == null) {
            return;
        }
        // Serialize concurrent vehicle saves/updates for the same driver without breaking existing multi-vehicle rows.
        jdbc.sql("SELECT id FROM user_profile WHERE id = :driverId FOR UPDATE")
                .param("driverId", driverId).query(UUID.class).optional();
        if (driverHasAnotherVehicle(driverId, excludeVehicleId)) {
            throw new VehicleRegistrationRejected(VehicleRegistrationRejected.Reason.ONE_VEHICLE_PER_DRIVER);
        }
    }

    @Override
    public boolean existsInAccount(UUID vehicleId, UUID accountId) {
        return jdbc.sql("SELECT COUNT(*) FROM vehicle WHERE id = :vehicleId AND account_id = :accountId AND state = 'ACTIVE'")
                .param("vehicleId", vehicleId).param("accountId", accountId).query(Integer.class).single() > 0;
    }

    @Override
    public boolean hasBlockingTrips(UUID vehicleId) {
        return jdbc.sql("SELECT COUNT(*) FROM trip WHERE vehicle_id = :vehicleId AND status IN ('PLANNED', 'ACTIVE')")
                .param("vehicleId", vehicleId).query(Integer.class).single() > 0;
    }

    /** Also true for an SOS that still waits for its alert. */
    @Override
    public boolean hasOpenSos(UUID vehicleId) {
        return jdbc.sql("""
                SELECT COUNT(*) FROM sos_event s LEFT JOIN alert a ON a.id = s.alert_id
                WHERE s.vehicle_id = :vehicleId AND a.closed_at IS NULL
                """)
                .param("vehicleId", vehicleId).query(Integer.class).single() > 0;
    }

    @Override
    @Transactional
    public <T> T withLockedAccount(UUID accountId, Supplier<T> work) {
        jdbc.sql("SELECT id FROM account WHERE id = :accountId FOR UPDATE")
                .param("accountId", accountId).query(UUID.class).optional()
                .orElseThrow(() -> new VehicleRegistrationRejected(VehicleRegistrationRejected.Reason.NO_ACCOUNT));
        return work.get();
    }

    /** A new vehicle starts with the engine off and the doors locked, until the device reports. */
    @Override
    @Transactional
    public VehicleSummary save(UUID accountId, NewVehicle vehicle) {
        lockAndEnsureSingleVehicle(vehicle.driverId(), null);
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, driver_id, plate, type, model, engine_state, doors_state)
                VALUES (:id, :accountId, :driverId, :plate, :type, :model, 'OFF', 'LOCKED')
                """)
                .param("id", id).param("accountId", accountId)
                .param("driverId", vehicle.driverId())
                .param("plate", vehicle.plate()).param("type", vehicle.type().name())
                .param("model", vehicle.model())
                .update();
        saveOwners(id, vehicle.ownerIds());
        saveDevice(id, vehicle);
        return toSummary(id, vehicle);
    }

    @Override
    @Transactional
    public VehicleSummary update(UUID accountId, UUID vehicleId, NewVehicle vehicle) {
        lockAndEnsureSingleVehicle(vehicle.driverId(), vehicleId);
        var settings = jdbc.sql("""
                UPDATE vehicle
                SET driver_id = :driverId, plate = :plate, type = :type, model = :model,
                    watch = watch AND :deviceType = 'GT06',
                    watch_armed = watch_armed AND :deviceType = 'GT06',
                    watch_since = CASE WHEN :deviceType = 'GT06' THEN watch_since END,
                    speed_limit = COALESCE(:speedLimit, speed_limit)
                WHERE id = :vehicleId AND account_id = :accountId
                RETURNING watch_since, speed_limit
                """)
                .param("driverId", vehicle.driverId())
                .param("plate", vehicle.plate()).param("type", vehicle.type().name())
                .param("model", vehicle.model()).param("deviceType", vehicle.deviceType())
                .param("speedLimit", vehicle.speedLimit())
                .param("vehicleId", vehicleId).param("accountId", accountId)
                .query(VehicleSettings.class).single();
        saveOwners(vehicleId, vehicle.ownerIds());
        saveDevice(vehicleId, vehicle);
        shareLinks.revokeIneligibleVehicleLinks(accountId);
        return new VehicleSummary(vehicleId, vehicle.plate(), vehicle.type(), vehicle.model(),
                vehicle.driverId(), vehicle.ownerIds(),
                new GpsDeviceInfo(vehicle.imei(), vehicle.deviceType(), vehicle.installationStatus()),
                settings.watchSince() == null ? null : settings.watchSince().toInstant(),
                settings.speedLimit() != null ? settings.speedLimit() : vehicle.type().defaultSpeedLimit());
    }

    /** Only the removed owners are deleted: a deleted row also ends the phone of that owner as GPS (FTW-369). */
    private void saveOwners(UUID vehicleId, List<UUID> ownerIds) {
        String removed = ownerIds.isEmpty() ? "" : " AND user_id NOT IN (:owners)";
        jdbc.sql("DELETE FROM vehicle_owner WHERE vehicle_id = :vehicle" + removed)
                .param("vehicle", vehicleId).param("owners", ownerIds).update();
        ownerIds.forEach(owner -> jdbc.sql("INSERT INTO vehicle_owner (vehicle_id, user_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
                .params(vehicleId, owner).update());
    }

    /** A new GPS keeps the phone as its backup. Without a GPS, the phone is the only device (FTW-289). */
    private void saveDevice(UUID vehicleId, NewVehicle vehicle) {
        if (!vehicle.isGps()) {
            jdbc.sql("DELETE FROM gps_device WHERE vehicle_id = ? AND type <> 'PHONE'").param(vehicleId).update();
        }
        String sameKind = vehicle.isGps() ? "type <> 'PHONE'" : "type = 'PHONE'";
        // The form does not send the ID of a backup phone: the linked phone stays as it is.
        String change = !vehicle.isGps() && !vehicle.hasImei() ? "NOTHING" : """
                UPDATE SET imei = EXCLUDED.imei, type = EXCLUDED.type, installation_status = EXCLUDED.installation_status
                """;
        jdbc.sql("""
                INSERT INTO gps_device (vehicle_id, imei, type, installation_status)
                VALUES (:vehicleId, :imei, :type, :status)
                ON CONFLICT (vehicle_id) WHERE %s DO %s
                """.formatted(sameKind, change))
                .param("vehicleId", vehicleId).param("imei", vehicle.imei()).param("type", vehicle.deviceType())
                .param("status", vehicle.installationStatus())
                .update();
    }

    @Override
    @Transactional
    public boolean archive(UUID accountId, UUID vehicleId) {
        int archived = jdbc.sql("""
                UPDATE vehicle
                SET state = 'ARCHIVED', archived_at = NOW(), driver_id = NULL,
                    watch = FALSE, watch_armed = FALSE, watch_since = NULL
                WHERE id = :vehicleId AND account_id = :accountId AND state = 'ACTIVE'
                """)
                .param("vehicleId", vehicleId).param("accountId", accountId)
                .update();
        if (archived == 0) {
            return false;
        }
        saveOwners(vehicleId, List.of());
        jdbc.sql("""
                UPDATE gps_device
                SET imei = NULL, installation_status = 'PENDING'
                WHERE vehicle_id = :vehicleId
                """).param("vehicleId", vehicleId).update();
        jdbc.sql("""
                UPDATE phone_tracker_link
                SET token_digest = NULL
                WHERE device_id IN (SELECT id FROM gps_device WHERE vehicle_id = :vehicleId)
                """).param("vehicleId", vehicleId).update();
        jdbc.sql("""
                UPDATE share_link
                SET revoked = TRUE
                WHERE vehicle_id = :vehicleId AND kind = 'VEHICLE' AND revoked = FALSE
                """).param("vehicleId", vehicleId).update();
        // Only an admin closes an SOS, with a note (FTW-186).
        jdbc.sql("""
                UPDATE alert
                SET closed_at = NOW()
                WHERE vehicle_id = :vehicleId AND type <> 'SOS' AND closed_at IS NULL
                """).param("vehicleId", vehicleId).update();
        return true;
    }

    @Override
    @Transactional
    public Optional<VehicleSummary> restore(UUID accountId, UUID vehicleId) {
        int restored = jdbc.sql("""
                UPDATE vehicle
                SET state = 'ACTIVE', archived_at = NULL
                WHERE id = :vehicleId AND account_id = :accountId AND state = 'ARCHIVED'
                """)
                .param("vehicleId", vehicleId).param("accountId", accountId)
                .update();
        if (restored == 0) {
            return Optional.empty();
        }
        return jdbc.sql("""
                SELECT v.id, v.plate, v.type AS vehicle_type, v.model, v.speed_limit,
                       d.imei, d.type, d.installation_status
                FROM vehicle v
                """ + MainDevice.JOIN + """
                WHERE v.id = :vehicleId AND v.account_id = :accountId
                """)
                .param("vehicleId", vehicleId).param("accountId", accountId)
                .query(RestoredRow.class)
                .optional()
                .map(row -> new VehicleSummary(
                        row.id(), row.plate(), VehicleType.valueOf(row.vehicleType()), row.model(),
                        null, null, null, List.of(),
                        new GpsDeviceInfo(row.imei(), row.type(), row.installationStatus()),
                        null,
                        row.speedLimit() != null ? row.speedLimit() : VehicleType.valueOf(row.vehicleType()).defaultSpeedLimit(),
                        VehicleState.ACTIVE, null));
    }

    private static VehicleSummary toSummary(UUID id, NewVehicle vehicle) {
        return new VehicleSummary(id, vehicle.plate(), vehicle.type(), vehicle.model(),
                vehicle.driverId(), vehicle.ownerIds(),
                new GpsDeviceInfo(vehicle.imei(), vehicle.deviceType(), vehicle.installationStatus()));
    }

    record VehicleSettings(@Nullable OffsetDateTime watchSince, @Nullable Integer speedLimit) {
    }

    record RestoredRow(UUID id, String plate, String vehicleType, String model,
                       @Nullable Integer speedLimit,
                       @Nullable String imei, String type, String installationStatus) {
    }
}
