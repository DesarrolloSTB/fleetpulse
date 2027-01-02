package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ZoneVisitPort;
import com.fleetpulse.coreapi.domain.zone.TrackedVehicle;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneVisit;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class JdbcZoneVisitAdapter implements ZoneVisitPort {
    private static final String OPEN = " WHERE zone_id = :zone AND vehicle_id = :vehicle AND left_at IS NULL ";

    private final JdbcClient jdbc;

    public JdbcZoneVisitAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Zone> findZones() {
        return jdbc.sql("SELECT * FROM zone").query(ZoneRows::toZone).list();
    }

    @Override
    public List<TrackedVehicle> findVehicles() {
        return jdbc.sql("""
                SELECT id, account_id FROM vehicle
                WHERE state = 'ACTIVE' AND account_id IN (SELECT account_id FROM zone)
                """).query((row, index) -> new TrackedVehicle(row.getObject("id", UUID.class),
                row.getObject("account_id", UUID.class))).list();
    }

    @Override
    public List<ZoneVisit> findOpen() {
        return jdbc.sql("SELECT * FROM zone_visit WHERE left_at IS NULL").query((row, index) ->
                new ZoneVisit(row.getObject("zone_id", UUID.class), row.getObject("vehicle_id", UUID.class),
                        row.getTimestamp("entered_at").toInstant(), row.getBoolean("confirmed"))).list();
    }

    @Override
    public void open(ZoneVisit visit) {
        on(visit, """
                INSERT INTO zone_visit (zone_id, vehicle_id, entered_at, confirmed)
                VALUES (:zone, :vehicle, :enteredAt, :confirmed) ON CONFLICT DO NOTHING
                """).param("enteredAt", visit.enteredAt().atOffset(ZoneOffset.UTC))
                .param("confirmed", visit.confirmed()).update();
    }

    @Override
    public boolean confirm(ZoneVisit visit) {
        return on(visit, "UPDATE zone_visit SET confirmed = TRUE" + OPEN + "AND NOT confirmed").update() == 1;
    }

    @Override
    public void forget(ZoneVisit visit) {
        on(visit, "DELETE FROM zone_visit" + OPEN + "AND NOT confirmed").update();
    }

    @Override
    public boolean close(ZoneVisit visit, Instant leftAt) {
        return on(visit, "UPDATE zone_visit SET left_at = :leftAt" + OPEN)
                .param("leftAt", leftAt.atOffset(ZoneOffset.UTC)).update() == 1;
    }

    private JdbcClient.StatementSpec on(ZoneVisit visit, String sql) {
        return jdbc.sql(sql).param("zone", visit.zoneId()).param("vehicle", visit.vehicleId());
    }
}
