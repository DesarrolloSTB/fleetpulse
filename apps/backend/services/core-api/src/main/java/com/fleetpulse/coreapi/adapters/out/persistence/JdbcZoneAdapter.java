package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.ZonePort;
import com.fleetpulse.coreapi.application.usecase.TripRejected;
import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice;
import java.sql.Types;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcZoneAdapter implements ZonePort {
    private final JdbcClient jdbc;

    public JdbcZoneAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Zone> findByAccount(UUID accountId) {
        return jdbc.sql("SELECT * FROM zone WHERE account_id = ? ORDER BY name, id").param(accountId)
                .query(ZoneRows::toZone).list();
    }

    @Override
    public Zone create(Zone zone) {
        return save("""
                INSERT INTO zone (id, account_id, name, lat, lon, radius, notice, notice_from, notice_until, placed_at)
                VALUES (:id, :account, :name, :lat, :lon, :radius, :notice, :from, :until, :placedAt)
                RETURNING *
                """, zone).orElseThrow();
    }

    @Override
    @Transactional
    public Optional<Zone> update(Zone zone) {
        jdbc.sql("""
                DELETE FROM zone_visit v USING zone z
                WHERE z.id = v.zone_id AND z.id = :id AND z.account_id = :account AND v.left_at IS NULL
                  AND (z.lat, z.lon, z.radius) <> (:lat, :lon, :radius)
                """).param("id", zone.id()).param("account", zone.accountId())
                .param("lat", zone.lat()).param("lon", zone.lon()).param("radius", zone.radius()).update();
        return save("""
                UPDATE zone SET name = :name, lat = :lat, lon = :lon, radius = :radius,
                    notice = :notice, notice_from = :from, notice_until = :until,
                    placed_at = CASE WHEN (lat, lon, radius) = (:lat, :lon, :radius) THEN placed_at ELSE :placedAt END
                WHERE id = :id AND account_id = :account
                RETURNING *
                """, zone);
    }

    @Override
    public boolean delete(UUID accountId, UUID zoneId) {
        return jdbc.sql("DELETE FROM zone WHERE id = ? AND account_id = ?").params(zoneId, accountId).update() > 0;
    }

    private Optional<Zone> save(String sql, Zone zone) {
        ZoneNotice notice = zone.notice();
        var hours = notice == null ? null : notice.hours();
        try {
            return jdbc.sql(sql).param("id", zone.id()).param("account", zone.accountId())
                    .param("name", zone.name()).param("lat", zone.lat()).param("lon", zone.lon())
                    .param("radius", zone.radius())
                    .param("notice", notice == null ? null : notice.when().name(), Types.VARCHAR)
                    .param("from", hours == null ? null : hours.from(), Types.TIME)
                    .param("until", hours == null ? null : hours.until(), Types.TIME)
                    .param("placedAt", zone.placedAt().atOffset(ZoneOffset.UTC))
                    .query(ZoneRows::toZone).optional();
        } catch (DuplicateKeyException taken) {
            throw new TripRejected(TripRejected.Reason.ZONE_NAME_TAKEN);
        }
    }
}
