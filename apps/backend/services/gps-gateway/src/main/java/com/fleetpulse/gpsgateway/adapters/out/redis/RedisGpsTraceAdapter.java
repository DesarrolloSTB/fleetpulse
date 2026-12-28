package com.fleetpulse.gpsgateway.adapters.out.redis;

import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.backup.PhoneTrace;
import com.fleetpulse.gpsgateway.domain.backup.Place;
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
                fixAt == null ? null : new Place(fixAt,
                        Double.parseDouble(trace.get("lat")), Double.parseDouble(trace.get("lng"))),
                flag(trace.get("ignition")),
                new PhoneTrace(flag(trace.get("aboard")), place(trace.get("rest")), place(trace.get("left")),
                        place(trace.get("truck")), place(trace.get("asked")),
                        time(trace.get("cover_from")), time(trace.get("cover_until"))));
    }

    @Override
    public void gpsSeen(UUID vehicleId, Instant now, @Nullable Position position, @Nullable Boolean ignition) {
        Map<String, String> seen = new HashMap<>(Map.of("seen_at", now.toString()));
        if (ignition != null) {
            seen.put("ignition", ignition.toString());
        }
        if (position != null && isNewest(vehicleId, position)) {
            seen.put("fix_at", position.recordedAt().toString());
            seen.put("lat", String.valueOf(position.lat()));
            seen.put("lng", String.valueOf(position.lon()));
        }
        hashes.putAll(key(vehicleId), seen);
    }

    /** An empty text is "nothing": one write changes all the fields at the same time. */
    @Override
    public void savePhone(UUID vehicleId, PhoneTrace phone) {
        hashes.putAll(key(vehicleId), Map.of(
                "aboard", text(phone.aboard()), "rest", text(phone.rest()), "left", text(phone.left()),
                "truck", text(phone.truck()), "asked", text(phone.asked()),
                "cover_from", text(phone.coverFrom()), "cover_until", text(phone.coverUntil())));
    }

    @Override
    public void phoneSeen(UUID vehicleId, @Nullable Instant at, boolean withVehicle) {
        hashes.putAll(key(vehicleId), Map.of("phone_at", text(at), "phone_with_vehicle", text(withVehicle)));
    }

    private boolean isNewest(UUID vehicleId, Position position) {
        Instant last = time(hashes.get(key(vehicleId), "fix_at"));
        return last == null || position.recordedAt().isAfter(last);
    }

    private static String text(@Nullable Object value) {
        if (value instanceof Place place) {
            return place.at() + "," + place.lat() + "," + place.lon();
        }
        return value == null ? "" : value.toString();
    }

    private static @Nullable Place place(@Nullable String value) {
        if (isEmpty(value)) {
            return null;
        }
        String[] parts = value.split(",");
        return new Place(Instant.parse(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]));
    }

    private static @Nullable Instant time(@Nullable String value) {
        return isEmpty(value) ? null : Instant.parse(value);
    }

    private static @Nullable Boolean flag(@Nullable String value) {
        return isEmpty(value) ? null : Boolean.valueOf(value);
    }

    private static boolean isEmpty(@Nullable String value) {
        return value == null || value.isEmpty();
    }

    private static String key(UUID vehicleId) {
        return "vehicle:" + vehicleId + ":gps";
    }
}
