package com.fleetpulse.gpsgateway.adapters.out.redis;

import com.fleetpulse.gpsgateway.application.port.out.FindMovementPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishStatusPort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.position.Movement;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Live state of a vehicle (Confluence 5.3): the hash that core-api reads and the channels that it
 * forwards to the web. A tracker sends its packets one after another, so read and then write is enough.
 */
@Component
class RedisLiveStatePublisher implements PublishPositionPort, PublishStatusPort, RecordStopPort, FindMovementPort {
    /** Same rule as VehicleStatus of core-api: online means a position less than 90 seconds old. */
    private static final Duration ONLINE_WINDOW = Duration.ofSeconds(90);

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hashes;
    private final JsonMapper json;

    RedisLiveStatePublisher(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.hashes = redis.opsForHash();
        this.json = json;
    }

    @Override
    public @Nullable Movement find(UUID vehicleId) {
        return MovementFields.read(hashes.entries(stateKey(vehicleId)));
    }

    /** A late position, for example one that a phone kept without internet, does not move the marker. */
    @Override
    public void publish(DeviceIdentity device, Position position, Movement movement) {
        String key = stateKey(device.vehicleId());
        String lastSeen = hashes.get(key, "last_seen");
        if (lastSeen != null && position.recordedAt().isBefore(Instant.parse(lastSeen))) {
            return;
        }
        Map<String, String> state = new HashMap<>();
        state.put("lat", String.valueOf(position.lat()));
        state.put("lng", String.valueOf(position.lon()));
        state.put("last_seen", position.recordedAt().toString());
        putIfReported(state, "speed", position.speedKmh());
        putIfReported(state, "heading", position.bearing());
        putIfReported(state, "ignition", position.ignition());
        putIfReported(state, "gps_signal", position.gpsSignal());
        MovementFields.write(state, movement);
        hashes.putAll(key, state);
        // The speed, heading and signal of the previous position are not valid for this one; the ignition is.
        for (String field : List.of("speed", "heading", "gps_signal")) {
            if (!state.containsKey(field)) {
                hashes.delete(key, field);
            }
        }
        send(device, state);
    }

    /** A late stop does not override a newer position or a newer stop. */
    @Override
    public void recordStop(DeviceIdentity device, Instant stoppedAt) {
        String key = stateKey(device.vehicleId());
        Map<String, String> state = hashes.entries(key);
        if (state.isEmpty()) {
            return;
        }
        String lastSeen = state.get("last_seen");
        if (lastSeen != null && Instant.parse(lastSeen).isAfter(stoppedAt)) {
            return;
        }
        String lastStop = state.get("stopped_at");
        if (lastStop != null && Instant.parse(lastStop).isAfter(stoppedAt)) {
            return;
        }
        hashes.put(key, "stopped_at", stoppedAt.toString());
    }

    /** Without a first position there is nothing to show: the next status comes after that position. */
    @Override
    public void publishStatus(DeviceIdentity device, DeviceStatus status) {
        String key = stateKey(device.vehicleId());
        Map<String, String> state = hashes.entries(key);
        if (state.isEmpty()) {
            return;
        }
        Map<String, String> reported = new HashMap<>();
        putIfReported(reported, "ignition", status.ignition());
        putIfReported(reported, "battery", status.battery());
        putIfReported(reported, "powered", status.powered());
        putIfReported(reported, "mobile_signal", status.mobileSignal());
        putIfReported(reported, "gps_signal", status.gpsSignal());
        // The movement ends with the engine: a vehicle that moves after that is on a tow truck (FTW-313).
        if ("true".equals(state.get("moving")) && "true".equals(state.get("ignition"))
                && Boolean.FALSE.equals(status.ignition())) {
            reported.put("moving", "false");
            reported.put("moving_since", Instant.now().toString());
        }
        Map<String, String> updated = new HashMap<>(state);
        updated.putAll(reported);
        // A phone does not report the engine or the power: it must not keep those of the GPS that it replaces.
        if (status.ignition() == null && status.powered() == null) {
            for (String field : List.of("ignition", "last_data", "powered", "mobile_signal")) {
                if (updated.remove(field) != null) {
                    hashes.delete(key, field);
                }
            }
        }
        // Also without a change: an engine packet proves that a parked vehicle still has signal (FTW-195).
        if (status.ignition() != null) {
            reported.put("last_data", Instant.now().toString());
        }
        hashes.putAll(key, reported);
        if (!updated.equals(state)) {
            send(device, updated);
        }
    }

    private void send(DeviceIdentity device, Map<String, String> state) {
        Instant time = Instant.parse(state.get("last_seen"));
        String speed = state.get("speed");
        String ignition = state.get("ignition");
        String battery = state.get("battery");
        String powered = state.get("powered");
        Movement movement = MovementFields.read(state);
        String message = json.writeValueAsString(new PositionMessage("position", device.vehicleId(), time,
                Double.parseDouble(state.get("lat")), Double.parseDouble(state.get("lng")),
                speed == null ? null : Double.valueOf(speed),
                ignition == null ? null : Boolean.valueOf(ignition),
                battery == null ? null : Integer.valueOf(battery),
                powered == null ? null : Boolean.valueOf(powered),
                state.get("gps_signal"),
                state.get("mobile_signal"),
                movement == null ? null : new PositionMessage.Movement(movement.moving(), movement.since()),
                time.isAfter(Instant.now().minus(ONLINE_WINDOW))));
        redis.convertAndSend("vehicle." + device.vehicleId() + ".position", message);
        redis.convertAndSend("account." + device.accountId() + ".positions", message);
    }

    private static void putIfReported(Map<String, String> state, String field, Object value) {
        if (value != null) {
            state.put(field, value.toString());
        }
    }

    private static String stateKey(UUID vehicleId) {
        return "vehicle:" + vehicleId + ":state";
    }
}
