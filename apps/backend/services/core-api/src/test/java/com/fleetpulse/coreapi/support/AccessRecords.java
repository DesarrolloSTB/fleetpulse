package com.fleetpulse.coreapi.support;

import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;

/** Rows a vehicle or user operation could change in the PostgreSQL fixture. */
public final class AccessRecords {
    private AccessRecords() {}

    public static List<String> read(JdbcClient jdbc) {
        return List.of("vehicle", "gps_device", "phone_tracker_link", "share_link", "user_profile").stream()
                .flatMap(table -> jdbc.sql("SELECT to_jsonb(t)::text FROM " + table + " t ORDER BY 1")
                        .query(String.class).list().stream()).toList();
    }
}
