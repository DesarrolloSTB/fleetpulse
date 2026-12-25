package com.fleetpulse.gpsgateway.adapters.out.persistence;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Registered trackers: {@code gps_device.imei} is unique (infra/db/postgres/schema.sql). */
@Repository
public class JdbcDeviceDirectory implements FindDeviceByImeiPort {
    private final JdbcClient jdbc;

    public JdbcDeviceDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DeviceIdentity> findByImei(String imei) {
        return jdbc.sql("""
                SELECT d.vehicle_id, v.account_id, a.plan, d.type, FALSE AS backup
                FROM gps_device d
                JOIN vehicle v ON v.id = d.vehicle_id
                JOIN account a ON a.id = v.account_id
                WHERE d.imei = :imei
                  AND v.state = 'ACTIVE'
                  AND NOT EXISTS (SELECT 1 FROM phone_tracker_link link WHERE link.device_id = d.id)
                """).param("imei", imei).query(DeviceIdentity.class).optional();
    }
}
