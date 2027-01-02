package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.GpsDeviceInfo;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import com.fleetpulse.coreapi.domain.zone.ZoneStay;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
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
                   ARRAY(SELECT user_id FROM vehicle_owner WHERE vehicle_id = v.id ORDER BY user_id) AS owner_ids,
                   v.watch_since, v.speed_limit, v.state, v.archived_at,
                   d.imei, d.type, d.installation_status, zone.name AS zone_name, stay.entered_at
            FROM user_profile p
            JOIN vehicle v ON v.account_id = p.account_id
            """ + MainDevice.JOIN + """
            LEFT JOIN user_profile driver ON driver.id = v.driver_id
            LEFT JOIN zone_visit stay ON stay.id = (
                SELECT visit.id FROM zone_visit visit JOIN zone z ON z.id = visit.zone_id
                WHERE visit.vehicle_id = v.id AND visit.left_at IS NULL AND visit.confirmed
                ORDER BY z.radius LIMIT 1)
            LEFT JOIN zone ON zone.id = stay.zone_id
            WHERE p.keycloak_id = :subject
              AND (p.role = 'ACCOUNT_ADMIN'
                   OR (p.role = 'DRIVER' AND v.driver_id = p.id)
                   OR (p.role = 'VEHICLE_OWNER' AND v.id IN (SELECT vehicle_id FROM vehicle_owner WHERE user_id = p.id)))
            """;

    private final JdbcClient jdbc;

    public JdbcVehicleCatalogAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<VehicleSummary> findVisibleTo(String subject) {
        return findVisibleTo(subject, VehicleState.ACTIVE);
    }

    @Override
    public List<VehicleSummary> findVisibleTo(String subject, VehicleState state) {
        return jdbc.sql(VISIBLE_SELECT + " AND v.state = :state ORDER BY v.plate")
                .param("subject", subject)
                .param("state", state.name())
                .query(JdbcVehicleCatalogAdapter::toSummary)
                .list();
    }

    @Override
    public Optional<VehicleSummary> findVisibleById(String subject, UUID vehicleId) {
        return jdbc.sql(VISIBLE_SELECT + " AND v.state = 'ACTIVE' AND v.id = :vehicleId")
                .param("subject", subject)
                .param("vehicleId", vehicleId)
                .query(JdbcVehicleCatalogAdapter::toSummary)
                .optional();
    }

    private static VehicleSummary toSummary(ResultSet row, int index) throws SQLException {
        var type = VehicleType.valueOf(row.getString("vehicle_type"));
        var speedLimit = row.getObject("speed_limit", Integer.class);
        return new VehicleSummary(
                row.getObject("id", UUID.class),
                row.getString("plate"),
                type,
                row.getString("model"),
                row.getObject("driver_id", UUID.class),
                row.getString("driver_name"),
                row.getString("driver_phone"),
                Arrays.stream((Object[]) row.getArray("owner_ids").getArray()).map(UUID.class::cast).toList(),
                new GpsDeviceInfo(row.getString("imei"), row.getString("type"), row.getString("installation_status")),
                instant(row, "watch_since"),
                speedLimit != null ? speedLimit : type.defaultSpeedLimit(),
                VehicleState.valueOf(row.getString("state")),
                instant(row, "archived_at"),
                row.getString("zone_name") == null ? null
                        : new ZoneStay(row.getString("zone_name"), instant(row, "entered_at")));
    }

    private static @Nullable Instant instant(ResultSet row, String column) throws SQLException {
        var value = row.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
