package com.fleetpulse.coreapi.adapters.out.persistence;

/** A vehicle can have a GPS and a backup phone (FTW-289): the app shows the phone only when there is no GPS. */
final class MainDevice {
    static final String JOIN = """
            JOIN gps_device d ON d.vehicle_id = v.id AND (d.type <> 'PHONE' OR NOT EXISTS (
                SELECT 1 FROM gps_device gps WHERE gps.vehicle_id = v.id AND gps.type <> 'PHONE'))
            """;

    private MainDevice() {
    }
}
