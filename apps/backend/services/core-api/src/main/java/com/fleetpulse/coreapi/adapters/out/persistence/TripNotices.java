package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Outbox events about trips, saved in the transaction of the change. n8n sends the emails (ADR-032). */
record TripNotices(JdbcClient jdbc, String publicUrl) {

    /** The customer of the route gets the link of the trip (FTW-74). Without a customer or an email there is no event. */
    void routeStarted(TripRoute route) {
        jdbc.sql("""
                INSERT INTO outbox_event (type, account_id, data)
                SELECT 'CustomerRouteStarted', a.id, jsonb_build_object('account', a.name, 'customer', c.name,
                    'origin', r.origin->>'name', 'destination', r.destination->>'name',
                    'url', CAST(:publicUrl AS text) || '/track/' || l.token, 'recipients', jsonb_build_array(c.email))
                FROM trip_route r JOIN customer c ON c.id = r.customer_id JOIN account a ON a.id = c.account_id
                JOIN share_link l ON l.trip_id = r.trip_id AND l.customer_id = c.id AND l.kind = 'TRIP'
                WHERE r.id = :route AND c.email LIKE '%_@_%' AND NOT l.revoked AND l.expires_at > now()
                """).param("publicUrl", publicUrl).param("route", route.id()).update();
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
