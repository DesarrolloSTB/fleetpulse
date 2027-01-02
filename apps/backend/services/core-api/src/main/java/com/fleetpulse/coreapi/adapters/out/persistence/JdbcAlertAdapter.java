package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.adapters.out.redis.AlertChanged;
import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.domain.alert.Alert;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy.Change;
import com.fleetpulse.coreapi.domain.alert.AlertType;
import com.fleetpulse.coreapi.domain.alert.MonitoredVehicle;
import com.fleetpulse.coreapi.domain.alert.PlannedRoad;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleType;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Alerts in PostgreSQL (FTW-197). Only the replica whose statement changed the row announces it. */
@Repository
public class JdbcAlertAdapter implements AlertPort {
    /** The email goes to the people of the account, or to the FleetPulse team when there are no recipients. */
    private static final String EVENT = """
            , event_written AS (
                INSERT INTO outbox_event (type, account_id, data)
                SELECT :event, v.account_id,
                       jsonb_build_object('alertId', a.id, 'vehicleId', v.id, 'plate', v.plate,
                                          'type', a.type, 'value', a.value, 'startedAt', a.started_at,
                                          'closedAt', a.closed_at, 'recipients',
                                          CASE WHEN a.type IN ('OFF_ROUTE', 'LOW_BATTERY', 'POWER_CUT', 'ENGINE_ON', 'MOVED') THEN
            """ + AlertRecipients.SQL + """
                                          END)
                FROM changed a JOIN vehicle v ON v.id = a.vehicle_id
            )
            SELECT * FROM changed
            """;

    /** The admin sees every vehicle of the account. The owner and the driver see theirs. */
    private static final String SEES_VEHICLE = """
            (p.role = 'ACCOUNT_ADMIN' OR (p.role = 'VEHICLE_OWNER' AND v.id IN (SELECT vehicle_id FROM vehicle_owner WHERE user_id = p.id))
             OR (p.role = 'DRIVER' AND v.driver_id = p.id))
            """;

    private static final String VISIBLE = """
            SELECT a.id, a.vehicle_id, a.type, a.value, a.started_at, a.closed_at, a.answered_by, a.answer,
                   COALESCE(a.lat, CAST(s.position ->> 'lat' AS DOUBLE PRECISION)) AS lat,
                   COALESCE(a.lon, CAST(s.position ->> 'lon' AS DOUBLE PRECISION)) AS lon,
                   COALESCE(a.position_at, CAST(s.position ->> 'at' AS TIMESTAMPTZ)) AS position_at
            FROM user_profile p
            JOIN vehicle v ON v.account_id = p.account_id
            JOIN alert a ON a.vehicle_id = v.id
            LEFT JOIN sos_event s ON s.alert_id = a.id
            WHERE p.keycloak_id = :subject
              AND (NOT :onlyActive OR a.closed_at IS NULL)
              AND\s""" + SEES_VEHICLE;

    private final JdbcClient jdbc;
    private final ApplicationEventPublisher events;

    public JdbcAlertAdapter(JdbcClient jdbc, ApplicationEventPublisher events) {
        this.jdbc = jdbc;
        this.events = events;
    }

    @Override
    public List<MonitoredVehicle> findMonitored() {
        return jdbc.sql("""
                SELECT v.id, v.account_id, v.type, v.watch, v.watch_armed, v.speed_limit,
                       ARRAY(SELECT a.type FROM alert a
                             WHERE a.vehicle_id = v.id AND a.closed_at IS NULL) AS open_types,
                       r.id AS route_id, r.planned_geometry, r.reached_road,
                       ARRAY(SELECT CAST(w.geometry AS TEXT) FROM route_way w
                             WHERE w.route_id = r.saved_route_id AND w.name IS NOT NULL) AS ways
                FROM vehicle v
                LEFT JOIN trip t ON t.vehicle_id = v.id AND t.status = 'ACTIVE'
                LEFT JOIN trip_route r ON r.trip_id = t.id AND r.status = 'ACTIVE'
                WHERE v.state = 'ACTIVE'
                """).query((rs, row) -> toMonitored(rs)).list();
    }

    @Override
    @Transactional
    public void apply(MonitoredVehicle vehicle, @Nullable LiveState live, AlertPolicy.Decision decision) {
        if (decision.armed() != vehicle.armed()) {
            jdbc.sql("UPDATE vehicle SET watch_armed = :armed WHERE id = :id")
                    .param("armed", decision.armed()).param("id", vehicle.id()).update();
        }
        var road = vehicle.road();
        if (road != null && decision.reachedRoad() && !road.reached()) {
            jdbc.sql("UPDATE trip_route SET reached_road = TRUE WHERE id = ?").param(road.routeId()).update();
        }
        decision.changes().forEach((type, change) -> {
            Optional<Alert> changed = switch (change.action()) {
                case OPEN -> open(vehicle.id(), type, change, live);
                case CLOSE -> close(vehicle.id(), type);
                case KEEP -> Optional.empty();
            };
            changed.ifPresent(alert -> events.publishEvent(new AlertChanged(vehicle.accountId(), alert)));
        });
    }

    @Override
    @Transactional
    public void note(UUID accountId, UUID vehicleId, AlertType type, String value, Instant at, LiveState live) {
        var alert = jdbc.sql("""
                INSERT INTO alert (vehicle_id, type, value, started_at, closed_at, lat, lon, position_at)
                VALUES (:vehicleId, :type, :value, :at, :at, :lat, :lon, :positionAt)
                RETURNING *
                """).param("vehicleId", vehicleId).param("type", type.name()).param("value", value)
                .param("at", at.atOffset(ZoneOffset.UTC)).param("lat", live.lat()).param("lon", live.lon())
                .param("positionAt", live.recordedAt().atOffset(ZoneOffset.UTC))
                .query((rs, row) -> toAlert(rs)).single();
        events.publishEvent(new AlertChanged(accountId, alert));
    }

    @Override
    public List<Alert> findVisible(String subject, boolean onlyActive) {
        return jdbc.sql(VISIBLE + " ORDER BY a.started_at DESC LIMIT 200")
                .param("subject", subject).param("onlyActive", onlyActive)
                .query((rs, row) -> toAlert(rs)).list();
    }

    @Override
    public List<Alert> findVisibleBetween(String subject, boolean onlyActive, Instant from, Instant to) {
        return jdbc.sql(VISIBLE + " AND a.started_at >= :from AND a.started_at < :to ORDER BY a.started_at DESC")
                .param("subject", subject).param("onlyActive", onlyActive)
                .param("from", from.atOffset(ZoneOffset.UTC)).param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> toAlert(rs)).list();
    }

    @Override
    public boolean answer(String subject, UUID alertId, String reason) {
        return jdbc.sql("""
                UPDATE alert a SET answered_by = p.name, answer = :reason
                FROM vehicle v JOIN user_profile p ON p.account_id = v.account_id
                WHERE a.id = :alert AND a.type = 'POWER_CUT' AND a.answer IS NULL
                  AND v.id = a.vehicle_id AND p.keycloak_id = :subject AND\s""" + SEES_VEHICLE)
                .param("reason", reason).param("alert", alertId).param("subject", subject).update() == 1;
    }

    @Override
    public Map<LocalDate, Integer> countByVehiclePerDay(
            UUID accountId, UUID vehicleId, Instant from, Instant to, ZoneId zone) {
        Map<LocalDate, Integer> counts = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT (a.started_at AT TIME ZONE :zone)::date AS day, COUNT(*) AS cnt
                FROM alert a
                JOIN vehicle v ON v.id = a.vehicle_id
                WHERE v.account_id = :accountId
                  AND v.id = :vehicleId
                  AND a.started_at >= :from
                  AND a.started_at < :to
                GROUP BY 1
                ORDER BY 1
                """)
                .param("zone", zone.getId())
                .param("accountId", accountId)
                .param("vehicleId", vehicleId)
                .param("from", from.atOffset(ZoneOffset.UTC))
                .param("to", to.atOffset(ZoneOffset.UTC))
                .query((rs, rowNum) -> {
                    counts.put(rs.getObject("day", LocalDate.class), rs.getInt("cnt"));
                    return null;
                })
                .list();
        return counts;
    }

    private Optional<Alert> open(UUID vehicleId, AlertType type, Change change, @Nullable LiveState live) {
        return jdbc.sql("""
                WITH changed AS (
                    INSERT INTO alert (vehicle_id, type, value, started_at, lat, lon, position_at)
                    VALUES (:vehicleId, :type, :value, :startedAt, :lat, :lon, :positionAt)
                    ON CONFLICT DO NOTHING
                    RETURNING *
                )""" + EVENT).param("event", "AlertOpened")
                .param("vehicleId", vehicleId).param("type", type.name()).param("value", change.value())
                .param("startedAt", change.startedAt() == null ? null : change.startedAt().atOffset(ZoneOffset.UTC))
                .param("lat", live == null ? null : live.lat(), Types.DOUBLE)
                .param("lon", live == null ? null : live.lon(), Types.DOUBLE)
                .param("positionAt", live == null ? null : live.recordedAt().atOffset(ZoneOffset.UTC),
                        Types.TIMESTAMP_WITH_TIMEZONE)
                .query((rs, row) -> toAlert(rs)).optional();
    }

    private Optional<Alert> close(UUID vehicleId, AlertType type) {
        return jdbc.sql("""
                WITH changed AS (
                    UPDATE alert SET closed_at = NOW()
                    WHERE vehicle_id = :vehicleId AND type = :type AND closed_at IS NULL
                    RETURNING *
                )""" + EVENT).param("event", "AlertClosed")
                .param("vehicleId", vehicleId).param("type", type.name())
                .query((rs, row) -> toAlert(rs)).optional();
    }

    private static MonitoredVehicle toMonitored(ResultSet rs) throws SQLException {
        Integer limit = rs.getObject("speed_limit", Integer.class);
        Set<AlertType> open = Arrays.stream((String[]) rs.getArray("open_types").getArray())
                .map(AlertType::valueOf).collect(Collectors.toSet());
        return new MonitoredVehicle(rs.getObject("id", UUID.class), rs.getObject("account_id", UUID.class),
                rs.getBoolean("watch"), rs.getBoolean("watch_armed"),
                limit != null ? limit : VehicleType.valueOf(rs.getString("type")).defaultSpeedLimit(), open,
                toRoad(rs));
    }

    private static @Nullable PlannedRoad toRoad(ResultSet rs) throws SQLException {
        String geometry = rs.getString("planned_geometry");
        LineString line = geometry == null ? null : RouteJson.readGeometry(geometry);
        if (line == null || !line.isRoad()) return null;
        var ways = Arrays.stream((String[]) rs.getArray("ways").getArray()).map(RouteJson::readGeometry);
        return new PlannedRoad(rs.getObject("route_id", UUID.class), Stream.concat(Stream.of(line), ways).toList(),
                rs.getBoolean("reached_road"));
    }

    private static Alert toAlert(ResultSet rs) throws SQLException {
        return new Alert(rs.getObject("id", UUID.class), rs.getObject("vehicle_id", UUID.class),
                AlertType.valueOf(rs.getString("type")), rs.getString("value"),
                rs.getObject("started_at", OffsetDateTime.class).toInstant(),
                toInstant(rs.getObject("closed_at", OffsetDateTime.class)), rs.getObject("lat", Double.class),
                rs.getObject("lon", Double.class), toInstant(rs.getObject("position_at", OffsetDateTime.class)),
                rs.getString("answered_by"), rs.getString("answer"));
    }

    private static @Nullable Instant toInstant(@Nullable OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }
}
