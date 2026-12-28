package com.fleetpulse.gpsgateway.application.usecase;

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

/** The same rules as the Redis adapter, without a container. */
public final class InMemoryGpsTraces implements GpsTracePort {
    private final Map<UUID, GpsTrace> traces = new HashMap<>();
    /** What the panel shows of the phone: "off", "with the vehicle" or "away". */
    String phone = "never";

    @Override
    public GpsTrace find(UUID vehicleId) {
        return traces.getOrDefault(vehicleId, GpsTrace.NOTHING);
    }

    @Override
    public void gpsSeen(UUID vehicleId, Instant now, @Nullable Position position, @Nullable Boolean ignition) {
        GpsTrace old = find(vehicleId);
        boolean newest = position != null
                && (old.fix() == null || position.recordedAt().isAfter(old.fix().at()));
        traces.put(vehicleId, new GpsTrace(now,
                newest ? new Place(position.recordedAt(), position.lat(), position.lon()) : old.fix(),
                ignition == null ? old.ignition() : ignition, old.phone()));
    }

    @Override
    public void savePhone(UUID vehicleId, PhoneTrace phone) {
        traces.put(vehicleId, find(vehicleId).with(phone));
    }

    @Override
    public void phoneSeen(UUID vehicleId, @Nullable Instant at, boolean withVehicle) {
        phone = at == null ? "off" : withVehicle ? "with the vehicle" : "away";
    }
}
