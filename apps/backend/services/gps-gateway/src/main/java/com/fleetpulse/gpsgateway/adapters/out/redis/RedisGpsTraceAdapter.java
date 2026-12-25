package com.fleetpulse.gpsgateway.adapters.out.redis;

import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace.Fix;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** The hash {@code vehicle:{id}:gps}. The GPS and the phone write different fields, so they do not collide. */
@Component
class RedisGpsTraceAdapter implements GpsTracePort {
    private final HashOperations<String, String, String> hashes;

    RedisGpsTraceAdapter(StringRedisTemplate redis) {
        this.hashes = redis.opsForHash();
    }

    @Override
    public GpsTrace find(UUID vehicleId) {
        Map<String, String> trace = hashes.entries(key(vehicleId));
        Instant fixAt = time(trace.get("fix_at"));
        return new GpsTrace(
                Instant.parse(trace.getOrDefault("seen_at", Instant.EPOCH.toString())),
                fixAt == null ? null : new Fix(fixAt,
                        Double.parseDouble(trace.get("lat")), Double.parseDouble(trace.get("lng"))),
                flag(trace.get("ignition")),
                flag(trace.get("phone_near")),
                time(trace.get("cover_from")),
                time(trace.get("cover_until")));
    }

    @Override
    public void gpsSeen(UUID vehicleId, Instant now, @Nullable Position position, @Nullable Boolean ignition) {
        Map<String, String> seen = new HashMap<>(Map.of("seen_at", now.toString()));
        put(seen, "ignition", ignition);
        if (position != null && isNewest(vehicleId, position)) {
            seen.put("fix_at", position.recordedAt().toString());
            seen.put("lat", String.valueOf(position.lat()));
            seen.put("lng", String.valueOf(position.lon()));
        }
        hashes.putAll(key(vehicleId), seen);
    }

    @Override
    public void savePhone(UUID vehicleId, GpsTrace trace) {
        Map<String, String> phone = new HashMap<>();
        put(phone, "phone_near", trace.phoneNear());
        put(phone, "cover_from", trace.coverFrom());
        put(phone, "cover_until", trace.coverUntil());
        hashes.putAll(key(vehicleId), phone);
    }

    @Override
    public void forgetPhone(UUID vehicleId) {
        hashes.delete(key(vehicleId), "phone_near");
    }

    private boolean isNewest(UUID vehicleId, Position position) {
        Instant last = time(hashes.get(key(vehicleId), "fix_at"));
        return last == null || position.recordedAt().isAfter(last);
    }

    private static void put(Map<String, String> fields, String name, @Nullable Object value) {
        if (value != null) {
            fields.put(name, value.toString());
        }
    }

    private static @Nullable Instant time(@Nullable String value) {
        return value == null ? null : Instant.parse(value);
    }

    private static @Nullable Boolean flag(@Nullable String value) {
        return value == null ? null : Boolean.valueOf(value);
    }

    private static String key(UUID vehicleId) {
        return "vehicle:" + vehicleId + ":gps";
    }
}
