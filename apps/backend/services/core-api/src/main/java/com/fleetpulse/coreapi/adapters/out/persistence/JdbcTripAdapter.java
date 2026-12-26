package com.fleetpulse.coreapi.adapters.out.persistence;

import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.TRIP_NOT_FOUND;
import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.VEHICLE_HAS_ACTIVE_TRIP;
import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.VEHICLE_NOT_FOUND;

import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.sql.Types;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcTripAdapter implements TripPort {
    private static final String FROM = " FROM trip t JOIN vehicle v ON v.id = t.vehicle_id ";
    private static final String SELECT = "SELECT t.*, v.plate AS vehicle_plate " + FROM;
    private static final String VISIBLE = """
             JOIN user_profile p ON p.account_id = v.account_id WHERE p.keycloak_id = :subject
             AND (p.role = 'ACCOUNT_ADMIN' OR (
                 EXISTS (SELECT FROM gps_device d WHERE d.vehicle_id = v.id)
                 AND ((p.role = 'DRIVER' AND p.id = v.driver_id)
                      OR (p.role = 'VEHICLE_OWNER' AND p.id = v.owner_id))))
            """;

    private final JdbcClient jdbc;
    private final TripRows rows;

    public JdbcTripAdapter(JdbcClient jdbc, @Value("${PUBLIC_BASE_URL:http://localhost:5173}") String publicUrl) {
        this.jdbc = jdbc;
        this.rows = new TripRows(jdbc, new TripNotices(jdbc, publicUrl));
    }

    @Override
    public Trip get(String subject, UUID id) {
        return only(jdbc.sql(SELECT + VISIBLE + " AND t.id = :id").param("subject", subject).param("id", id));
    }

    @Override
    public List<Trip> list(String subject, @Nullable String status) {
        return rows.read(jdbc.sql("WITH visible AS (" + SELECT + VISIBLE + """
                 AND (CAST(:status AS text) IS NULL OR t.status = :status)
                ), ranked AS (
                    SELECT *, row_number() OVER (PARTITION BY status ORDER BY created_at DESC, id) AS n FROM visible
                )
                SELECT * FROM ranked WHERE status <> 'ENDED' OR n <= 100
                ORDER BY CASE status WHEN 'ACTIVE' THEN 0 WHEN 'PLANNED' THEN 1 WHEN 'ARRIVED' THEN 2 ELSE 3 END,
                         created_at DESC, id
                """).param("subject", subject).param("status", status));
    }

    @Override
    public List<Trip> listBetween(String subject, @Nullable String status, Instant from, Instant to) {
        return rows.read(jdbc.sql(SELECT + VISIBLE + """
                 AND (CAST(:status AS text) IS NULL OR t.status = :status)
                 AND t.started_at >= :from AND t.started_at < :to
                ORDER BY t.started_at DESC, t.id
                """).param("subject", subject).param("status", status)
                .param("from", from.atOffset(ZoneOffset.UTC)).param("to", to.atOffset(ZoneOffset.UTC)));
    }

    @Override
    public List<Trip> active() {
        return rows.read(jdbc.sql(SELECT + " WHERE t.status = 'ACTIVE'"));
    }

    @Override
    public List<TripLink> links(String subject, UUID id) {
        get(subject, id);
        return jdbc.sql("""
                SELECT l.id, l.token, l.expires_at, l.revoked, c.name AS customer_name
                FROM share_link l JOIN customer c ON c.id = l.customer_id
                WHERE l.trip_id = :id AND l.kind = 'TRIP' AND EXISTS (
                    SELECT FROM trip_route r WHERE r.trip_id = l.trip_id AND r.customer_id = c.id AND r.status <> 'CANCELED')
                ORDER BY c.name
                """).param("id", id).query(TripLink.class).list();
    }

    @Override
    @Transactional
    public Trip plan(UUID account, UUID vehicle, List<TripRoute> routes) {
        UUID id = UUID.randomUUID();
        // Archiving holds this account row: wait for it, so an archived vehicle never gets a new trip.
        jdbc.sql("SELECT id FROM account WHERE id = :account FOR SHARE")
                .param("account", account).query(UUID.class).optional();
        int planned = jdbc.sql("""
                INSERT INTO trip (id, vehicle_id, status)
                SELECT :id, id, 'PLANNED' FROM vehicle
                WHERE id = :vehicle AND account_id = :account AND state = 'ACTIVE'
                """).param("id", id).param("vehicle", vehicle).param("account", account).update();
        if (planned == 0) throw new TripRejected(VEHICLE_NOT_FOUND);
        rows.saveRoutes(id, List.of(), routes);
        return only(jdbc.sql(SELECT + " WHERE t.id = :id").param("id", id));
    }

    @Override
    @Transactional
    public Trip change(UUID id, UnaryOperator<Trip> change) {
        Trip before = only(jdbc.sql(SELECT + " WHERE t.id = :id FOR UPDATE OF t").param("id", id));
        Trip after = change.apply(before);
        if (after.equals(before)) return before;
        try {
            rows.save(before, after);
        } catch (DuplicateKeyException conflict) {
            throw new TripRejected(VEHICLE_HAS_ACTIVE_TRIP);
        }
        return only(jdbc.sql(SELECT + " WHERE t.id = :id").param("id", id));
    }

    @Override
    public void endOldArrivals(OffsetDateTime cutoff) {
        jdbc.sql("UPDATE trip SET status = 'ENDED', ended_at = now() WHERE status = 'ARRIVED' AND arrived_at <= ?")
                .param(cutoff).update();
    }

    @Override
    public List<FinishedRoute> toMeasure(OffsetDateTime arrivedBefore) {
        return jdbc.sql("""
                SELECT r.id, v.account_id, t.vehicle_id, r.started_at, r.arrived_at
                FROM trip_route r JOIN trip t ON t.id = r.trip_id JOIN vehicle v ON v.id = t.vehicle_id
                WHERE r.status = 'ARRIVED' AND NOT r.measured AND r.arrived_at <= ? ORDER BY r.arrived_at
                """).param(arrivedBefore).query(FinishedRoute.class).list();
    }

    @Override
    public void measured(UUID route, @Nullable Double distanceKm, @Nullable Double movingMinutes) {
        jdbc.sql("""
                UPDATE trip_route SET distance_km = :km, moving_minutes = :minutes, measured = TRUE WHERE id = :id
                """).param("id", route).param("km", distanceKm, Types.DOUBLE).param("minutes", movingMinutes, Types.DOUBLE)
                .update();
    }

    private Trip only(JdbcClient.StatementSpec query) {
        return rows.read(query).stream().findFirst().orElseThrow(() -> new TripRejected(TRIP_NOT_FOUND));
    }
}
