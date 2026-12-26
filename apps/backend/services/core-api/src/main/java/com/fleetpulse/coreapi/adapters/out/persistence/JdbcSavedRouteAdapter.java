package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.SavedRoutePort;
import com.fleetpulse.coreapi.domain.trip.CalculationType;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.SavedRoute;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcSavedRouteAdapter implements SavedRoutePort {
    private static final String SELECT = """
            SELECT id, account_id, name,
                   CAST(origin AS TEXT) AS origin_json,
                   CAST(destination AS TEXT) AS destination_json,
                   CAST(geometry AS TEXT) AS geometry_json,
                   calculation_type
            FROM saved_route
            """;

    private final JdbcClient jdbc;

    public JdbcSavedRouteAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<SavedRoute> findByAccount(UUID accountId) {
        return jdbc.sql(SELECT + " WHERE account_id = :accountId AND listed ORDER BY name, id")
                .param("accountId", accountId)
                .query(this::map)
                .list();
    }

    @Override
    public Optional<SavedRoute> findById(UUID accountId, UUID routeId) {
        return jdbc.sql(SELECT + " WHERE account_id = :accountId AND id = :routeId")
                .param("accountId", accountId)
                .param("routeId", routeId)
                .query(this::map)
                .optional();
    }

    @Override
    public SavedRoute create(UUID accountId, String name, Place origin, Place destination,
                             LineString geometry, CalculationType calculationType, boolean listed) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO saved_route (id, account_id, name, origin, destination, geometry, calculation_type, listed)
                VALUES (:id, :accountId, :name, CAST(:origin AS jsonb), CAST(:destination AS jsonb),
                        CAST(:geometry AS jsonb), :calculationType, :listed)
                """)
                .param("listed", listed)
                .param("id", id)
                .param("accountId", accountId)
                .param("name", name)
                .param("origin", RouteJson.writePlace(origin), Types.VARCHAR)
                .param("destination", RouteJson.writePlace(destination), Types.VARCHAR)
                .param("geometry", RouteJson.writeGeometry(geometry), Types.VARCHAR)
                .param("calculationType", calculationType.name())
                .update();
        return new SavedRoute(id, accountId, name, origin, destination, geometry, calculationType);
    }

    @Transactional
    @Override
    public Optional<SavedRoute> update(UUID accountId, UUID routeId, String name, Place origin,
                                       Place destination, LineString geometry, CalculationType calculationType) {
        forgetWays(accountId, routeId, origin, destination);
        int updated = jdbc.sql("""
                UPDATE saved_route
                SET name = :name, origin = CAST(:origin AS jsonb), destination = CAST(:destination AS jsonb),
                    geometry = CAST(:geometry AS jsonb), calculation_type = :calculationType
                WHERE id = :routeId AND account_id = :accountId
                """)
                .param("name", name)
                .param("origin", RouteJson.writePlace(origin), Types.VARCHAR)
                .param("destination", RouteJson.writePlace(destination), Types.VARCHAR)
                .param("geometry", RouteJson.writeGeometry(geometry), Types.VARCHAR)
                .param("calculationType", calculationType.name())
                .param("routeId", routeId)
                .param("accountId", accountId)
                .update();
        return updated == 0 ? Optional.empty()
                : Optional.of(new SavedRoute(routeId, accountId, name, origin, destination,
                        geometry, calculationType));
    }

    @Override
    public boolean isPending(UUID accountId, UUID routeId) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT FROM trip_route t JOIN saved_route r ON r.id = t.saved_route_id
                               WHERE r.id = :routeId AND r.account_id = :accountId AND t.status = 'PLANNED')
                """)
                .param("routeId", routeId)
                .param("accountId", accountId)
                .query(Boolean.class)
                .single();
    }

    @Override
    public boolean delete(UUID accountId, UUID routeId) {
        return jdbc.sql("DELETE FROM saved_route WHERE id = :routeId AND account_id = :accountId")
                .param("routeId", routeId)
                .param("accountId", accountId)
                .update() > 0;
    }

    private SavedRoute map(ResultSet row, int index) throws SQLException {
        return new SavedRoute(
                row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class),
                row.getString("name"),
                RouteJson.readPlace(row.getString("origin_json")),
                RouteJson.readPlace(row.getString("destination_json")),
                RouteJson.readGeometry(row.getString("geometry_json")),
                CalculationType.valueOf(row.getString("calculation_type")));
    }

    /** The other ways go between the old places. A new name of a place changes nothing (FTW-335). */
    private void forgetWays(UUID accountId, UUID routeId, Place origin, Place destination) {
        jdbc.sql("""
                DELETE FROM route_way WHERE route_id = (
                    SELECT id FROM saved_route WHERE id = :routeId AND account_id = :accountId
                    AND (origin - 'name' <> CAST(:origin AS jsonb) - 'name'
                         OR destination - 'name' <> CAST(:destination AS jsonb) - 'name'))
                """)
                .param("routeId", routeId)
                .param("accountId", accountId)
                .param("origin", RouteJson.writePlace(origin), Types.VARCHAR)
                .param("destination", RouteJson.writePlace(destination), Types.VARCHAR)
                .update();
    }
}
