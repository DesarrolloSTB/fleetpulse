package com.fleetpulse.gpsgateway.adapters.out.persistence;

import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Checks the token of a linked phone against the digest stored in {@code phone_tracker_link}. */
@Repository
public class JdbcTrackerTokenAdapter implements TrackerTokenPort {
    private final JdbcClient jdbc;

    public JdbcTrackerTokenAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<DeviceIdentity> findDevice(String deviceId, @Nullable String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        byte[] digest = sha256(token);
        return jdbc.sql("""
                SELECT d.vehicle_id, v.account_id, a.plan, d.type, l.token_digest,
                       EXISTS (SELECT 1 FROM gps_device gps
                               WHERE gps.vehicle_id = v.id AND gps.type <> 'PHONE') AS backup
                FROM gps_device d
                JOIN phone_tracker_link l ON l.device_id = d.id
                JOIN vehicle v ON v.id = d.vehicle_id
                JOIN account a ON a.id = v.account_id
                WHERE d.imei = :deviceId
                  AND d.type = 'PHONE'
                  AND v.state = 'ACTIVE'
                  AND l.token_digest IS NOT NULL
                """).param("deviceId", deviceId).query((rs, row) -> new Candidate(
                        new DeviceIdentity(
                                rs.getObject("vehicle_id", UUID.class),
                                rs.getObject("account_id", UUID.class),
                                Plan.valueOf(rs.getString("plan")),
                                rs.getString("type"),
                                rs.getBoolean("backup")),
                        MessageDigest.isEqual(rs.getBytes("token_digest"), digest)))
                .optional()
                .filter(Candidate::tokenMatches)
                .map(Candidate::device);
    }

    private static byte[] sha256(String token) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.US_ASCII));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** The digest is compared in constant time inside the row mapper, so no array is kept. */
    private record Candidate(DeviceIdentity device, boolean tokenMatches) {
    }
}
