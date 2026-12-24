package com.fleetpulse.coreapi.adapters.out.persistence;

import static com.fleetpulse.coreapi.application.usecase.TripRejected.Reason.*;

import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

abstract class JdbcTripTransitions {
    final JdbcClient jdbc;
    JdbcTripTransitions(JdbcClient jdbc) { this.jdbc = jdbc; }

    public abstract Trip get(String subject, UUID id);

    private static final String ASSIGNED = """
             AND EXISTS (SELECT FROM vehicle v JOIN user_profile p ON p.account_id = v.account_id
                         WHERE v.id = trip.vehicle_id AND p.keycloak_id = :subject
                           AND (p.role = 'ACCOUNT_ADMIN' OR (p.role = 'DRIVER' AND p.id = v.driver_id
                                AND EXISTS (SELECT FROM gps_device d WHERE d.vehicle_id = v.id))))
            """;

    @Transactional
    public Trip start(String subject, UUID id) {
        try {
            return change(subject, id, jdbc.sql("""
                    UPDATE trip SET status = 'ACTIVE', started_at = now() WHERE id = :id AND status = 'PLANNED'
                    """ + ASSIGNED));
        } catch (DuplicateKeyException conflict) {
            throw new TripRejected(VEHICLE_HAS_ACTIVE_TRIP);
        }
    }

    @Transactional
    public Trip end(String subject, UUID id) {
        return change(subject, id, jdbc.sql("""
                UPDATE trip SET status = 'ENDED', ended_at = now() WHERE id = :id
                  AND status IN ('ACTIVE', 'PLANNED', 'ARRIVED')
                  AND EXISTS (SELECT FROM vehicle v JOIN user_profile p ON p.account_id = v.account_id
                              WHERE v.id = trip.vehicle_id AND p.keycloak_id = :subject AND p.role = 'ACCOUNT_ADMIN')
                """));
    }

    @Transactional
    public Trip arrive(String subject, UUID id, @Nullable LiveState position, boolean far) {
        var update = jdbc.sql("""
                WITH changed AS (
                    UPDATE trip SET status = 'ARRIVED', arrived_at = now(), arrived_far = :far,
                        arrived_position = CASE WHEN CAST(:lat AS float8) IS NULL THEN NULL ELSE
                            jsonb_build_object('lat', CAST(:lat AS float8), 'lon', CAST(:lon AS float8)) END
                    WHERE id = :id AND status = 'ACTIVE'
                """ + ASSIGNED + """
                    RETURNING *
                ), notified AS (
                    INSERT INTO outbox_event (type, account_id, data)
                    SELECT 'TripArrivedFar', v.account_id, jsonb_build_object(
                        'tripId', t.id, 'plate', v.plate, 'customer', c.name, 'recipients',
                        ARRAY(SELECT email FROM user_profile WHERE account_id = v.account_id
                              AND role = 'ACCOUNT_ADMIN' AND email IS NOT NULL ORDER BY email))
                    FROM changed t JOIN vehicle v ON v.id = t.vehicle_id JOIN customer c ON c.id = t.customer_id
                    WHERE t.arrived_far
                ) SELECT count(*) FROM changed
                """).param("subject", subject).param("id", id).param("far", far)
                .param("lat", position == null ? null : position.lat()).param("lon", position == null ? null : position.lon());
        return result(subject, id, update.query(Integer.class).single());
    }

    private Trip change(String subject, UUID id, JdbcClient.StatementSpec query) {
        return result(subject, id, query.param("subject", subject).param("id", id).update());
    }

    private Trip result(String subject, UUID id, int count) {
        Trip trip = get(subject, id);
        if (count == 0) throw new TripRejected(INVALID_TRIP_STATUS);
        return trip;
    }

    public void observe(Trip trip, LiveState position, boolean near, boolean arrived, OffsetDateTime now) {
        String set = arrived ? """
                status = 'ARRIVED', arrived_at = :now,
                arrived_position = jsonb_build_object('lat', CAST(:lat AS float8), 'lon', CAST(:lon AS float8))
                """ : "near_destination_since = :since";
        var query = jdbc.sql("UPDATE trip SET " + set + """
                 WHERE id = :id AND status = 'ACTIVE' AND near_destination_since IS NOT DISTINCT FROM CAST(:expected AS timestamptz)
                """).param("id", trip.id()).param("expected", trip.nearDestinationSince());
        if (arrived) query.param("now", now).param("lat", position.lat()).param("lon", position.lon());
        else query.param("since", near ? now : null);
        query.update();
    }

    public void endOldArrivals(OffsetDateTime cutoff) {
        jdbc.sql("UPDATE trip SET status = 'ENDED', ended_at = now() WHERE status = 'ARRIVED' AND arrived_at <= ?")
                .param(cutoff).update();
    }
}
