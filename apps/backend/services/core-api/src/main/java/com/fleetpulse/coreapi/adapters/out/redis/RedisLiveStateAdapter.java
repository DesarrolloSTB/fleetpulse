package com.fleetpulse.coreapi.adapters.out.redis;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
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
    public void deleteLiveState(UUID vehicleId) {
        redis.delete("vehicle:" + vehicleId + ":state");
    }

    @Override
    public Optional<LiveState> findLiveState(UUID vehicleId, Instant now) {
        Map<String, String> hash = redis.<String, String>opsForHash()
                .entries("vehicle:" + vehicleId + ":state");
        if (hash.isEmpty()) {
            return Optional.empty();
        }
        Instant recordedAt = Instant.parse(hash.get("last_seen"));
        String stop = hash.get("stopped_at");
        Instant stoppedAt = stop == null ? null : Instant.parse(stop);
        Boolean ignition = optionalBoolean(hash.get("ignition"));
        // Time of the last engine packet (FTW-195): it can be newer than the last position.
        String lastData = hash.get("last_data");
        Instant engineAt = lastData == null ? recordedAt : Instant.parse(lastData);
        VehicleStatus status = VehicleStatus.of(recordedAt, engineAt, stoppedAt, ignition, now);
        boolean stopped = status == VehicleStatus.TRACKING_STOPPED;
        String battery = hash.get("battery");
        return Optional.of(new LiveState(
                Double.parseDouble(hash.get("lat")),
                Double.parseDouble(hash.get("lng")),
                optionalNumber(hash.get("speed")),
                optionalNumber(hash.get("heading")),
                ignition,
                recordedAt,
                !stopped && recordedAt.isAfter(now.minus(ONLINE_WINDOW)),
                status,
                stopped ? stoppedAt : null,
                engineAt.isAfter(recordedAt) ? engineAt : recordedAt,
                battery == null ? null : Integer.valueOf(battery),
                optionalBoolean(hash.get("powered"))));
    }

    private static Double optionalNumber(String value) {
        return value == null ? null : Double.valueOf(value);
    }

    private static Boolean optionalBoolean(String value) {
        return value == null ? null : Boolean.valueOf(value);
    }
}
