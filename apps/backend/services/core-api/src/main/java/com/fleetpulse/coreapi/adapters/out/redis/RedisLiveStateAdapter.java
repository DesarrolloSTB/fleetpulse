package com.fleetpulse.coreapi.adapters.out.redis;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.Movement;
import com.fleetpulse.coreapi.domain.vehicle.Signal;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDevices;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class RedisLiveStateAdapter implements LiveStatePort {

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
        Double speed = optionalNumber(hash.get("speed"));
        Movement movement = movement(hash);
        VehicleStatus status = VehicleStatus.of(recordedAt, engineAt, stoppedAt, ignition, speed,
                movement != null && movement.moving(), now);
        boolean stopped = status == VehicleStatus.TRACKING_STOPPED;
        String battery = hash.get("battery");
        return Optional.of(new LiveState(
                Double.parseDouble(hash.get("lat")),
                Double.parseDouble(hash.get("lng")),
                speed,
                optionalNumber(hash.get("heading")),
                ignition,
                recordedAt,
                !stopped && VehicleStatus.isRecent(recordedAt, speed, now),
                status,
                stopped ? stoppedAt : null,
                engineAt.isAfter(recordedAt) ? engineAt : recordedAt,
                battery == null ? null : Integer.valueOf(battery),
                optionalBoolean(hash.get("powered")),
                optionalSignal(hash.get("gps_signal")),
                optionalSignal(hash.get("mobile_signal")),
                status == VehicleStatus.ONLINE ? movement : null));
    }

    /** What gps-gateway saves when a vehicle has a GPS and a phone (FTW-289). */
    @Override
    public Optional<VehicleDevices> findDevices(UUID vehicleId, Instant now) {
        Map<String, String> hash = redis.<String, String>opsForHash()
                .entries("vehicle:" + vehicleId + ":gps");
        return hash.isEmpty() ? Optional.empty() : Optional.of(VehicleDevices.of(
                optionalTime(hash.get("seen_at")), optionalTime(hash.get("fix_at")),
                "false".equals(hash.get("ignition")),
                optionalTime(hash.get("phone_at")), "true".equals(hash.get("phone_with_vehicle")),
                optionalTime(hash.get("cover_until")), now));
    }

    /** Absent until the first position after FTW-314. */
    private static Movement movement(Map<String, String> hash) {
        String since = hash.get("moving_since");
        return since == null ? null : new Movement(Boolean.parseBoolean(hash.get("moving")), Instant.parse(since));
    }

    private static Double optionalNumber(String value) {
        return value == null ? null : Double.valueOf(value);
    }

    private static Signal optionalSignal(String value) {
        return value == null ? null : Signal.valueOf(value);
    }

    private static @Nullable Instant optionalTime(@Nullable String value) {
        return value == null || value.isEmpty() ? null : Instant.parse(value);
    }

    private static Boolean optionalBoolean(String value) {
        return value == null ? null : Boolean.valueOf(value);
    }
}
