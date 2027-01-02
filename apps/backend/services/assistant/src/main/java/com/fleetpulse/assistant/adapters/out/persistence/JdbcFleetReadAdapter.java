package com.fleetpulse.assistant.adapters.out.persistence;

import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.mapping;
import static java.util.stream.Collectors.toList;

import com.fleetpulse.assistant.application.port.out.FleetReadPort;
import com.fleetpulse.assistant.domain.mcp.AlertSnapshot;
import com.fleetpulse.assistant.domain.mcp.CallerContext;
import com.fleetpulse.assistant.domain.mcp.CallerRole;
import com.fleetpulse.assistant.domain.mcp.TripRouteSummary;
import com.fleetpulse.assistant.domain.mcp.TripSnapshot;
import com.fleetpulse.assistant.domain.mcp.VehicleSnapshot;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * FTW-119: read-only PostgreSQL queries mirroring core-api REST tenant and role visibility
 * ({@code JdbcVehicleCatalogAdapter}, {@code JdbcAlertAdapter}, {@code JdbcTripAdapter}).
 */
@Repository
public class JdbcFleetReadAdapter implements FleetReadPort {

    private static final String MAIN_DEVICE_JOIN = """
            JOIN gps_device d ON d.vehicle_id = v.id AND (d.type <> 'PHONE' OR NOT EXISTS (
                SELECT 1 FROM gps_device gps WHERE gps.vehicle_id = v.id AND gps.type <> 'PHONE'))
            """;

    private static final String ACCOUNT_AND_ROLE_FILTER = """
            v.account_id = :accountId
              AND (:role = 'ACCOUNT_ADMIN'
                   OR (:role = 'VEHICLE_OWNER' AND v.id IN (SELECT vehicle_id FROM vehicle_owner WHERE user_id = :profileId))
                   OR (:role = 'DRIVER' AND v.driver_id = :profileId))
            """;

    private static final String VEHICLE_SELECT = """
            SELECT v.id, v.plate, v.type AS vehicle_type, v.model, v.engine_state, v.doors_state,
                   v.watch, v.speed_limit, d.type AS device_type, d.installation_status
            FROM vehicle v
            """ + MAIN_DEVICE_JOIN + """
            WHERE\s""" + ACCOUNT_AND_ROLE_FILTER + """
              AND v.state = 'ACTIVE'
            """;

    private final JdbcClient jdbc;

    public JdbcFleetReadAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<CallerContext> findCallerBySubject(String subject) {
        return jdbc.sql("""
                SELECT a.id AS account_id, p.id AS profile_id, p.role, a.plan, a.status AS account_status
                FROM user_profile p
                JOIN account a ON a.id = p.account_id
                WHERE p.keycloak_id = :subject
                """)
                .param("subject", subject)
                .query((rs, rowNum) -> {
                    Optional<CallerRole> role = CallerRole.parse(rs.getString("role"));
                    if (role.isEmpty()) {
                        return null;
                    }
                    return new CallerContext(
                            rs.getObject("account_id", UUID.class),
                            rs.getObject("profile_id", UUID.class),
                            role.get(),
                            rs.getString("plan"),
                            rs.getString("account_status"));
                })
                .optional()
                .flatMap(Optional::ofNullable);
    }

    @Override
    public List<VehicleSnapshot> listVehicles(CallerContext caller, int limit) {
        return jdbc.sql(VEHICLE_SELECT + " ORDER BY v.plate LIMIT :limit")
                .param("accountId", caller.accountId())
                .param("role", caller.role().name())
                .param("profileId", caller.profileId())
                .param("limit", limit)
                .query(VehicleRow.class)
                .list()
                .stream()
                .map(VehicleRow::toSnapshot)
                .toList();
    }

    @Override
    public Optional<VehicleSnapshot> findVehicleByPlate(CallerContext caller, String plate) {
        return jdbc.sql(VEHICLE_SELECT + " AND LOWER(v.plate) = LOWER(:plate)")
                .param("accountId", caller.accountId())
                .param("role", caller.role().name())
                .param("profileId", caller.profileId())
                .param("plate", plate)
                .query(VehicleRow.class)
                .optional()
                .map(VehicleRow::toSnapshot);
    }

    @Override
    public List<AlertSnapshot> listAlerts(
            CallerContext caller, Instant from, Instant to, @Nullable String type, int limit) {
        return jdbc.sql("""
                SELECT a.id, a.vehicle_id, v.plate, a.type, a.value, a.started_at, a.closed_at
                FROM alert a
                JOIN vehicle v ON v.id = a.vehicle_id
                WHERE\s""" + ACCOUNT_AND_ROLE_FILTER + """
                  AND a.started_at >= :from
                  AND a.started_at < :to
                  AND (CAST(:type AS VARCHAR) IS NULL OR a.type = :type)
                ORDER BY a.started_at DESC, a.id
                LIMIT :limit
                """)
                .param("accountId", caller.accountId())
                .param("role", caller.role().name())
                .param("profileId", caller.profileId())
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .param("type", type, Types.VARCHAR)
                .param("limit", limit)
                .query(AlertRow.class)
                .list()
                .stream()
                .map(AlertRow::toSnapshot)
                .toList();
    }

    @Override
    public List<TripSnapshot> listTrips(
            CallerContext caller, Instant from, Instant to, @Nullable String status, int limit) {
        List<TripRow> trips = jdbc.sql("""
                SELECT t.id, t.vehicle_id, v.plate, t.status, t.created_at, t.started_at, t.arrived_at, t.ended_at
                FROM trip t
                JOIN vehicle v ON v.id = t.vehicle_id
                WHERE\s""" + ACCOUNT_AND_ROLE_FILTER + """
                  AND (:role = 'ACCOUNT_ADMIN' OR EXISTS (SELECT 1 FROM gps_device d WHERE d.vehicle_id = v.id))
                  AND t.created_at >= :from
                  AND t.created_at < :to
                  AND (CAST(:status AS VARCHAR) IS NULL OR t.status = :status)
                ORDER BY t.created_at DESC, t.id
                LIMIT :limit
                """)
                .param("accountId", caller.accountId())
                .param("role", caller.role().name())
                .param("profileId", caller.profileId())
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .param("status", status, Types.VARCHAR)
                .param("limit", limit)
                .query(TripRow.class)
                .list();

        if (trips.isEmpty()) {
            return List.of();
        }
        List<UUID> tripIds = trips.stream().map(TripRow::id).toList();
        Map<UUID, List<TripRouteSummary>> routesByTrip = jdbc.sql("""
                SELECT r.trip_id, c.name AS customer_name, r.status, r.arrived_at, r.arrived_far
                FROM trip_route r
                LEFT JOIN customer c ON c.id = r.customer_id
                WHERE r.trip_id IN (:tripIds)
                ORDER BY r.position
                """)
                .param("tripIds", tripIds)
                .query(RouteRow.class)
                .list()
                .stream()
                .collect(groupingBy(RouteRow::tripId, mapping(RouteRow::toSummary, toList())));

        return trips.stream()
                .map(row -> row.toSnapshot(routesByTrip.getOrDefault(row.id(), List.of())))
                .toList();
    }

    private static @Nullable Instant toInstant(@Nullable OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }

    record VehicleRow(
            UUID id,
            String plate,
            String vehicleType,
            String model,
            String engineState,
            String doorsState,
            boolean watch,
            @Nullable Integer speedLimit,
            String deviceType,
            String installationStatus) {
        VehicleSnapshot toSnapshot() {
            return new VehicleSnapshot(
                    id, plate, vehicleType, model, engineState, doorsState,
                    watch, speedLimit, deviceType, installationStatus);
        }
    }

    record AlertRow(
            UUID id,
            UUID vehicleId,
            String plate,
            String type,
            @Nullable String value,
            OffsetDateTime startedAt,
            @Nullable OffsetDateTime closedAt) {
        AlertSnapshot toSnapshot() {
            return new AlertSnapshot(id, vehicleId, plate, type, value, startedAt.toInstant(), toInstant(closedAt));
        }
    }

    record TripRow(
            UUID id,
            UUID vehicleId,
            String plate,
            String status,
            OffsetDateTime createdAt,
            @Nullable OffsetDateTime startedAt,
            @Nullable OffsetDateTime arrivedAt,
            @Nullable OffsetDateTime endedAt) {
        TripSnapshot toSnapshot(List<TripRouteSummary> routes) {
            return new TripSnapshot(
                    id, vehicleId, plate, status, createdAt.toInstant(),
                    toInstant(startedAt), toInstant(arrivedAt), toInstant(endedAt), routes);
        }
    }

    record RouteRow(
            UUID tripId,
            @Nullable String customerName,
            String status,
            @Nullable OffsetDateTime arrivedAt,
            boolean arrivedFar) {
        TripRouteSummary toSummary() {
            return new TripRouteSummary(customerName, status, toInstant(arrivedAt), arrivedFar);
        }
    }
}
