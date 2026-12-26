package com.fleetpulse.gpsgateway.adapters.out.redis;

import com.fleetpulse.gpsgateway.domain.position.Movement;
import java.time.Instant;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** The movement inside the live state of a vehicle (FTW-314). core-api reads the last two fields. */
final class MovementFields {
    private MovementFields() {
    }

    static void write(Map<String, String> state, Movement movement) {
        state.put("place_lat", String.valueOf(movement.lat()));
        state.put("place_lng", String.valueOf(movement.lon()));
        state.put("place_at", movement.at().toString());
        state.put("moving", String.valueOf(movement.moving()));
        state.put("moving_since", movement.since().toString());
    }

    static @Nullable Movement read(Map<String, String> state) {
        if (!state.containsKey("place_at")) {
            return null;
        }
        return new Movement(
                Double.parseDouble(state.get("place_lat")),
                Double.parseDouble(state.get("place_lng")),
                Instant.parse(state.get("place_at")),
                Instant.parse(state.get("last_seen")),
                Boolean.parseBoolean(state.get("moving")),
                Instant.parse(state.get("moving_since")));
    }
}
