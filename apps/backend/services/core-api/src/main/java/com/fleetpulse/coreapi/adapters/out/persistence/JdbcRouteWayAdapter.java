package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.RouteWayPort;
import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.RouteWay;
import java.sql.Types;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcRouteWayAdapter implements RouteWayPort {

    private static final String OF_ACCOUNT = " AND route_id IN (SELECT id FROM saved_route WHERE account_id = :account)";

    private final JdbcClient jdbc;

    public JdbcRouteWayAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The admin sees the question for 7 days, so after that the next trip can ask again. */
    @Override
    public List<LineString> knownRoads(UUID tripRouteId) {
        return jdbc.sql("""
                SELECT CAST(planned_geometry AS TEXT) FROM trip_route WHERE id = :id
                UNION ALL
                SELECT CAST(w.geometry AS TEXT) FROM route_way w JOIN trip_route r ON r.saved_route_id = w.route_id
                LEFT JOIN trip_route seen ON seen.id = w.trip_route_id
                WHERE r.id = :id AND (w.name IS NOT NULL OR seen.arrived_at > now() - INTERVAL '7 days')
                """).param("id", tripRouteId).query(String.class).list().stream().map(RouteJson::readGeometry).toList();
    }

    @Override
    public void found(FinishedRoute route, LineString geometry, double distanceKm) {
        jdbc.sql("""
                INSERT INTO route_way (route_id, trip_route_id, geometry, distance_km)
                VALUES (:route, :trip, CAST(:geometry AS jsonb), :km) ON CONFLICT (trip_route_id) DO NOTHING
                """).param("route", route.routeId()).param("trip", route.id())
                .param("geometry", RouteJson.writeGeometry(geometry), Types.VARCHAR).param("km", distanceKm).update();
    }

    @Override
    public List<RouteWay> findByAccount(UUID accountId) {
        return jdbc.sql("""
                SELECT w.id, w.route_id, w.trip_route_id, w.name, CAST(w.geometry AS TEXT) AS geometry, w.distance_km
                FROM route_way w JOIN saved_route s ON s.id = w.route_id
                WHERE s.account_id = ? ORDER BY w.name, w.id
                """).param(accountId).query((row, index) -> new RouteWay(row.getObject("id", UUID.class),
                row.getObject("route_id", UUID.class), row.getObject("trip_route_id", UUID.class), row.getString("name"),
                RouteJson.readGeometry(row.getString("geometry")), row.getDouble("distance_km"))).list();
    }

    @Override
    public boolean save(UUID accountId, UUID wayId, String name) {
        return jdbc.sql("UPDATE route_way SET name = :name WHERE id = :id" + OF_ACCOUNT)
                .param("name", name).param("id", wayId).param("account", accountId).update() > 0;
    }

    @Override
    public boolean delete(UUID accountId, UUID wayId) {
        return jdbc.sql("DELETE FROM route_way WHERE id = :id" + OF_ACCOUNT)
                .param("id", wayId).param("account", accountId).update() > 0;
    }
}
