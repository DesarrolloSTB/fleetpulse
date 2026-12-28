package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Outbox events about trips, saved in the transaction of the change. n8n sends the emails (ADR-032). */
record TripNotices(JdbcClient jdbc, String publicUrl) {

    /** The customer of the route gets the link of the trip (FTW-74). Without a customer or an email there is no event. */
    void routeStarted(TripRoute route) {
        sendLink("CustomerRouteStarted", route.id(), 0);
    }

    /** Somebody sends the link (FTW-347). False when the customer got it less than five minutes ago. */
    boolean linkShared(UUID route) {
        return sendLink("CustomerLinkShared", route, 5);
    }

    /** One statement, so two people that send it at the same time make only one email. */
    private boolean sendLink(String type, UUID route, int pauseMinutes) {
        return jdbc.sql("""
                WITH link AS (
                    UPDATE share_link l SET emailed_at = now()
                    FROM trip_route r JOIN customer c ON c.id = r.customer_id JOIN account a ON a.id = c.account_id
                    WHERE r.id = :route AND l.trip_id = r.trip_id AND l.customer_id = c.id AND l.kind = 'TRIP'
                      AND c.email LIKE '%_@_%' AND NOT l.revoked AND l.expires_at > now()
                      AND (l.emailed_at IS NULL OR l.emailed_at <= now() - make_interval(mins => :pause))
                    RETURNING a.id AS account_id, l.token, c.email, a.name AS account, c.name AS customer,
                              r.origin->>'name' AS origin, r.destination->>'name' AS destination)
                INSERT INTO outbox_event (type, account_id, data)
                SELECT :type, account_id, jsonb_build_object('account', account, 'customer', customer,
                    'origin', origin, 'destination', destination,
                    'url', CAST(:publicUrl AS text) || '/track/' || token, 'recipients', jsonb_build_array(email))
                FROM link
                """).param("type", type).param("route", route).param("pause", pauseMinutes)
                .param("publicUrl", publicUrl).update() > 0;
    }

    void arrivedFar(Trip trip, TripRoute route) {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                SELECT 'TripArrivedFar', v.account_id, jsonb_build_object(
                    'tripId', CAST(:trip AS uuid), 'plate', v.plate, 'customer', CAST(:customer AS text), 'recipients',
                    ARRAY(SELECT email FROM user_profile WHERE account_id = v.account_id
                          AND role = 'ACCOUNT_ADMIN' AND email IS NOT NULL ORDER BY email))
                FROM vehicle v WHERE v.id = :vehicle
                """).param("trip", trip.id()).param("customer", route.customerName())
                .param("vehicle", trip.vehicleId()).update();
    }
}
