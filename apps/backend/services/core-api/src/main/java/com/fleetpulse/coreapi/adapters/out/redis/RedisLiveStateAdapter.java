package com.fleetpulse.coreapi.adapters.out.redis;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisLiveStateAdapter implements LiveStatePort {
    private static final Duration ONLINE_WINDOW = Duration.ofSeconds(30);

    private final StringRedisTemplate redis;

    public RedisLiveStateAdapter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Optional<LiveState> findLiveState(UUID vehicleId, Instant now) {
        Map<String, String> hash = redis.<String, String>opsForHash()
                .entries("vehicle:" + vehicleId + ":state");
        if (hash.isEmpty()) {
            return Optional.empty();
        }
        Instant recordedAt = Instant.parse(hash.get("last_seen"));
        boolean online = recordedAt.isAfter(now.minus(ONLINE_WINDOW));
        return Optional.of(new LiveState(
                Double.parseDouble(hash.get("lat")),
                Double.parseDouble(hash.get("lng")),
                optionalNumber(hash.get("speed")),
                optionalNumber(hash.get("heading")),
                optionalBoolean(hash.get("ignition")),
                recordedAt,
                online));
    }

    private static Double optionalNumber(String value) {
        return value == null ? null : Double.valueOf(value);
    }

    private static Boolean optionalBoolean(String value) {
        return value == null ? null : Boolean.valueOf(value);
    }
}
