package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcVehicleCatalogAdapter implements VehicleCatalogPort {
    private static final String VISIBLE_SELECT = """
            SELECT v.id, v.plate, v.type AS vehicle_type, v.model, v.driver_id,
                   driver.name AS driver_name, driver.phone AS driver_phone,
                   v.owner_id, v.watch, v.speed_limit,
                   d.imei, d.type, d.installation_status
            FROM user_profile p
            JOIN vehicle v ON v.account_id = p.account_id
            JOIN gps_device d ON d.vehicle_id = v.id
            LEFT JOIN user_profile driver ON driver.id = v.driver_id
            WHERE p.keycloak_id = :subject
              AND (p.role = 'ACCOUNT_ADMIN'
                   OR (p.role = 'DRIVER' AND v.driver_id = p.id)
                   OR (p.role = 'VEHICLE_OWNER' AND v.owner_id = p.id))
            """;

    private final JdbcClient jdbc;

    public JdbcVehicleCatalogAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<VehicleSummary> findVisibleTo(String subject) {
        return jdbc.sql(VISIBLE_SELECT + " ORDER BY v.plate")
                .param("subject", subject)
                .query(VehicleRow.class)
                .list()
                .stream()
                .map(JdbcVehicleCatalogAdapter::toSummary)
                .toList();
    }

    @Override
    public Optional<VehicleSummary> findVisibleById(String subject, UUID vehicleId) {
        return jdbc.sql(VISIBLE_SELECT + " AND v.id = :vehicleId")
                .param("subject", subject)
                .param("vehicleId", vehicleId)
                .query(VehicleRow.class)
                .optional()
                .map(JdbcVehicleCatalogAdapter::toSummary);
    }

    private static VehicleSummary toSummary(VehicleRow row) {
        return new VehicleSummary(
                row.id(),
                row.plate(),
                VehicleType.valueOf(row.vehicleType()),
                row.model(),
                row.driverId(),
                row.driverName(),
                row.driverPhone(),
                row.ownerId(),
                new GpsDeviceInfo(row.imei(), row.type(), row.installationStatus()),
                row.watch(),
                row.speedLimit() != null ? row.speedLimit() : VehicleType.valueOf(row.vehicleType()).defaultSpeedLimit());
    }

    record VehicleRow(UUID id, String plate, String vehicleType, String model, UUID driverId,
                      String driverName, String driverPhone, UUID ownerId,
                      boolean watch, @Nullable Integer speedLimit, String imei, String type, String installationStatus) {
    }
}
