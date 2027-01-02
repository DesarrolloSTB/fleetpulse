package com.fleetpulse.coreapi.adapters.out.persistence;

import com.fleetpulse.coreapi.application.port.out.PhoneLinkPort;
import com.fleetpulse.coreapi.domain.vehicle.PhoneLink;
import java.sql.Types;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.security.SecureRandom;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class JdbcPhoneLinkAdapter implements PhoneLinkPort {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String VISIBLE_VEHICLE = """
            FROM vehicle v JOIN user_profile p ON p.account_id = v.account_id
            WHERE v.id = :vehicle AND v.state = 'ACTIVE' AND p.keycloak_id = :subject
              AND (p.role = 'ACCOUNT_ADMIN' OR (p.role = 'DRIVER' AND v.driver_id = p.id)
                   OR (p.role = 'VEHICLE_OWNER' AND v.id IN (SELECT vehicle_id FROM vehicle_owner WHERE user_id = p.id)))
            """;
    /** An owner puts their phone only when the admin says that they also drive (FTW-345). */
    private static final String ABOARD = VISIBLE_VEHICLE + " AND (p.role <> 'VEHICLE_OWNER' OR p.also_drives)";
    private final JdbcClient jdbc;

    public JdbcPhoneLinkAdapter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public Optional<String> link(String subject, UUID vehicleId, byte[] tokenDigest) {
        // The GPS of the vehicle stays (FTW-289). Lock the vehicle before replacing its phone so reassignment and relinking serialize.
        var userId = lockUser(ABOARD, subject, vehicleId);
        if (userId.isEmpty()) {
            return Optional.empty();
        }
        jdbc.sql("DELETE FROM gps_device WHERE vehicle_id = ? AND type = 'PHONE'").param(vehicleId).update();
        for (int attempt = 0; attempt < 5; attempt++) {
            String imei = String.format(Locale.ROOT, "%015d", RANDOM.nextLong(1_000_000_000_000_000L));
            UUID deviceId = UUID.randomUUID();
            int inserted = jdbc.sql("""
                    INSERT INTO gps_device (id, vehicle_id, imei, type, installation_status)
                    VALUES (?, ?, ?, 'PHONE', 'INSTALLED') ON CONFLICT (imei) DO NOTHING
                    """).params(deviceId, vehicleId, imei).update();
            if (inserted == 1) {
                jdbc.sql("INSERT INTO phone_tracker_link (device_id, linked_by, token_digest) VALUES (?, ?, ?)")
                        .params(deviceId, userId.get(), tokenDigest).update();
                return Optional.of(imei);
            }
        }
        throw new IllegalStateException("Could not allocate a unique phone tracker ID");
    }

    @Override
    public Optional<PhoneLink> find(String subject, UUID vehicleId) {
        return jdbc.sql("""
                SELECT (SELECT u.name FROM gps_device d JOIN phone_tracker_link l ON l.device_id = d.id
                        JOIN user_profile u ON u.id = l.linked_by
                        WHERE d.vehicle_id = v.id AND d.type = 'PHONE' AND l.token_digest IS NOT NULL) AS linked_by
                """ + VISIBLE_VEHICLE).param("vehicle", vehicleId).param("subject", subject)
                .query(PhoneLink.class).optional();
    }

    @Override
    @Transactional
    public boolean unlink(String subject, UUID vehicleId, @Nullable String deviceId) {
        var userId = lockUser(VISIBLE_VEHICLE, subject, vehicleId);
        if (userId.isEmpty()) {
            return false;
        }
        jdbc.sql("""
                UPDATE phone_tracker_link l SET token_digest = NULL
                FROM gps_device d
                WHERE d.id = l.device_id AND d.vehicle_id = :vehicle AND d.type = 'PHONE'
                  AND CASE WHEN :device IS NULL THEN l.linked_by = :user ELSE d.imei = :device END
                """).param("vehicle", vehicleId).param("user", userId.get()).param("device", deviceId, Types.VARCHAR).update();
        return true;
    }

    private Optional<UUID> lockUser(String from, String subject, UUID vehicleId) {
        return jdbc.sql("SELECT p.id " + from + " FOR UPDATE OF v").param("vehicle", vehicleId).param("subject", subject).query(UUID.class).optional();
    }
}
