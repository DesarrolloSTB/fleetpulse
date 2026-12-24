package com.fleetpulse.coreapi.adapters.out.persistence;

import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.*;

import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripLink;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcTripAdapter extends JdbcTripTransitions implements TripPort {
    static final String FROM = """
             FROM trip t JOIN vehicle v ON v.id = t.vehicle_id JOIN customer c ON c.id = t.customer_id
            """;
    static final String VISIBLE = """
             JOIN user_profile p ON p.account_id = v.account_id WHERE p.keycloak_id = :subject
             AND (p.role = 'ACCOUNT_ADMIN' OR (
                 EXISTS (SELECT FROM gps_device d WHERE d.vehicle_id = v.id)
                 AND ((p.role = 'DRIVER' AND p.id = v.driver_id)
                      OR (p.role = 'VEHICLE_OWNER' AND p.id = v.owner_id))))
            """;
    private static final String SELECT = """
            SELECT t.*, v.plate AS vehicle_plate, c.name AS customer_name,
                   (t.destination->>'lat')::float8 AS destination_lat,
                   (t.destination->>'lon')::float8 AS destination_lon
            """ + FROM;

    public JdbcTripAdapter(JdbcClient jdbc) { super(jdbc); }

    public Trip get(String subject, UUID id) {
        return jdbc.sql(SELECT + VISIBLE + " AND t.id = :id").param("id", id).param("subject", subject)
                .query(Trip.class).optional().orElseThrow(() -> new TripRejected(TRIP_NOT_FOUND));
    }

    public List<Trip> list(String subject, @Nullable String status) {
        return jdbc.sql("WITH visible AS (" + SELECT + VISIBLE + """
                 AND (CAST(:status AS text) IS NULL OR t.status = :status)
                ), ranked AS (
                    SELECT *, row_number() OVER (PARTITION BY status ORDER BY created_at DESC, id) AS n FROM visible
                )
                SELECT * FROM ranked WHERE status <> 'ENDED' OR n <= 100
                ORDER BY CASE status WHEN 'ACTIVE' THEN 0 WHEN 'PLANNED' THEN 1 WHEN 'ARRIVED' THEN 2 ELSE 3 END,
                         created_at DESC, id
                """).param("subject", subject).param("status", status).query(Trip.class).list();
    }

    public List<Trip> active() {
        return jdbc.sql(SELECT + " WHERE t.status = 'ACTIVE'").query(Trip.class).list();
    }

    public TripLink link(String subject, UUID id) {
        return jdbc.sql("SELECT l.id, l.token, l.expires_at, l.revoked " + FROM
                + " JOIN share_link l ON l.trip_id = t.id AND l.kind = 'TRIP' " + VISIBLE + " AND t.id = :id")
                .param("subject", subject).param("id", id).query(TripLink.class).optional()
                .orElseThrow(() -> new TripRejected(TRIP_NOT_FOUND));
    }

    @Transactional
    public Trip plan(UUID account, UUID vehicle, UUID customer, UUID route, String token, String subject) {
        UUID id = UUID.randomUUID();
        String result = jdbc.sql("""
                WITH v AS (SELECT v.id FROM vehicle v JOIN user_profile p ON p.account_id = v.account_id
                              WHERE v.id = :vehicle AND v.account_id = :account
                                AND p.keycloak_id = :subject AND p.role = 'ACCOUNT_ADMIN'),
                     c AS (SELECT id FROM customer WHERE id = :customer AND account_id = :account),
                     r AS (SELECT * FROM saved_route WHERE id = :route AND account_id = :account),
                     planned AS (
                         INSERT INTO trip (id, vehicle_id, customer_id, origin, destination, planned_geometry, status)
                         SELECT :id, v.id, c.id, r.origin, r.destination, r.geometry, 'PLANNED' FROM v,c,r RETURNING id
                     ), linked AS (
                         INSERT INTO share_link (token, kind, trip_id, expires_at)
                         SELECT :token, 'TRIP', id, now() + interval '90 days' FROM planned
                     )
                SELECT CASE WHEN NOT EXISTS (SELECT FROM v) THEN 'VEHICLE_NOT_FOUND'
                            WHEN NOT EXISTS (SELECT FROM c) THEN 'CUSTOMER_NOT_FOUND'
                            WHEN NOT EXISTS (SELECT FROM r) THEN 'ROUTE_NOT_FOUND' ELSE 'OK' END
                """).param("account", account).param("vehicle", vehicle).param("customer", customer)
                .param("route", route).param("id", id).param("token", token).param("subject", subject)
                .query(String.class).single();
        if (!result.equals("OK")) throw new TripRejected(TripRejected.Reason.valueOf(result));
        return get(subject, id);
    }
}
