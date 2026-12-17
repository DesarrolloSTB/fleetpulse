package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcVehicleCatalogAdapter implements VehicleCatalogPort {
    private final JdbcClient jdbc;

    public JdbcVehicleCatalogAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<VehicleSummary> findVisibleTo(String subject) {
        return jdbc.sql("""
                SELECT v.id, v.plate, v.model, v.driver_id, v.owner_id,
                       d.imei, d.type, d.ownership, d.installation_status
                FROM user_profile p
                JOIN vehicle v ON v.account_id = p.account_id
                JOIN gps_device d ON d.vehicle_id = v.id
                WHERE p.keycloak_id = :subject
                  AND (p.role = 'ACCOUNT_ADMIN'
                       OR (p.role = 'DRIVER' AND v.driver_id = p.id)
                       OR (p.role = 'VEHICLE_OWNER' AND v.owner_id = p.id))
                ORDER BY v.plate
                """).param("subject", subject).query(VehicleRow.class).list().stream()
                .map(row -> new VehicleSummary(
                        row.id(),
                        row.plate(),
                        row.model(),
                        row.driverId(),
                        row.ownerId(),
                        new GpsDeviceInfo(row.imei(), row.type(), row.ownership(), row.installationStatus())))
                .toList();
    }

    record VehicleRow(UUID id, String plate, String model, UUID driverId, UUID ownerId,
                      String imei, String type, String ownership, String installationStatus) {
    }
}
