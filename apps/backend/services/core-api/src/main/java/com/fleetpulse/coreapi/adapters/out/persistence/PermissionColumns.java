package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.domain.user.Permissions;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

/** The columns of {@link Permissions} in {@code user_profile}, for the adapters that read or write a user. */
final class PermissionColumns {
    static final String SELECT = "p.can_share_links, p.can_share_customer, p.can_add_trips, p.also_drives";

    private PermissionColumns() {
    }

    static Permissions read(ResultSet row) throws SQLException {
        return new Permissions(row.getBoolean("can_share_links"), row.getBoolean("can_share_customer"),
                row.getBoolean("can_add_trips"), row.getBoolean("also_drives"));
    }

    static Map<String, Boolean> params(Permissions can) {
        return Map.of("sharePrivate", can.sharePrivate(), "shareCustomer", can.shareCustomer(),
                "changeTrips", can.changeTrips(), "alsoDrives", can.alsoDrives());
    }
}
