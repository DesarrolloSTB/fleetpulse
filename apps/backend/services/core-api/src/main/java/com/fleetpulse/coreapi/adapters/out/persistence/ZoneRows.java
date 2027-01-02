package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.zone.Zone;
import com.fleetpulse.coreapi.domain.zone.ZoneNotice;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads the rows of the table zone. */
final class ZoneRows {
    private ZoneRows() {
    }

    static Zone toZone(ResultSet row, int index) throws SQLException {
        return new Zone(row.getObject("id", UUID.class), row.getObject("account_id", UUID.class),
                row.getString("name"), row.getDouble("lat"), row.getDouble("lon"), row.getInt("radius"),
                toNotice(row), row.getTimestamp("placed_at").toInstant());
    }

    private static @Nullable ZoneNotice toNotice(ResultSet row) throws SQLException {
        String when = row.getString("notice");
        LocalTime from = row.getObject("notice_from", LocalTime.class);
        return when == null ? null : new ZoneNotice(ZoneNotice.When.valueOf(when), from == null ? null
                : new ZoneNotice.Hours(from, row.getObject("notice_until", LocalTime.class)));
    }
}
