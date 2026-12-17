package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.VehicleRegistryPort;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcVehicleRegistryAdapter implements VehicleRegistryPort {
    private final JdbcClient jdbc;

    public JdbcVehicleRegistryAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public int countByAccount(UUID accountId) {
        return jdbc.sql("SELECT COUNT(*) FROM vehicle WHERE account_id = :accountId")
                .param("accountId", accountId).query(Integer.class).single();
    }

    @Override
    public boolean plateExists(String plate) {
        return jdbc.sql("SELECT COUNT(*) FROM vehicle WHERE plate = :plate")
                .param("plate", plate).query(Integer.class).single() > 0;
    }

    @Override
    public boolean imeiExists(String imei) {
        return jdbc.sql("SELECT COUNT(*) FROM gps_device WHERE imei = :imei")
                .param("imei", imei).query(Integer.class).single() > 0;
    }

    @Override
    public boolean isUserOfAccount(UUID userId, UUID accountId) {
        return jdbc.sql("SELECT COUNT(*) FROM user_profile WHERE id = :userId AND account_id = :accountId")
                .param("userId", userId).param("accountId", accountId).query(Integer.class).single() > 0;
    }

    /** A new vehicle starts with the engine off and the doors locked, until the device reports. */
    @Override
    @Transactional
    public VehicleSummary save(UUID accountId, NewVehicle vehicle) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO vehicle (id, account_id, driver_id, owner_id, plate, model, engine_state, doors_state)
                VALUES (:id, :accountId, :driverId, :ownerId, :plate, :model, 'OFF', 'LOCKED')
                """)
                .param("id", id).param("accountId", accountId)
                .param("driverId", vehicle.driverId()).param("ownerId", vehicle.ownerId())
                .param("plate", vehicle.plate()).param("model", vehicle.model())
                .update();
        jdbc.sql("""
                INSERT INTO gps_device (vehicle_id, imei, type, ownership, installation_status)
                VALUES (:vehicleId, :imei, :type, :ownership, :status)
                """)
                .param("vehicleId", id).param("imei", vehicle.imei()).param("type", vehicle.deviceType())
                .param("ownership", vehicle.ownership()).param("status", vehicle.installationStatus())
                .update();
        return new VehicleSummary(id, vehicle.plate(), vehicle.model(), vehicle.driverId(), vehicle.ownerId(),
                new GpsDeviceInfo(vehicle.imei(), vehicle.deviceType(), vehicle.ownership(),
                        vehicle.installationStatus()));
    }
}
