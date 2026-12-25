package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The same rules as the Redis adapter, without a container. */
public final class InMemoryGpsTraces implements GpsTracePort {
    private final Map<UUID, GpsTrace> traces = new HashMap<>();

    @Override
    public GpsTrace find(UUID vehicleId) {
        return traces.getOrDefault(vehicleId, GpsTrace.NOTHING);
    }

    @Override
    public void gpsSeen(UUID vehicleId, Instant now, @Nullable Position position, @Nullable Boolean ignition) {
        GpsTrace old = traces.getOrDefault(vehicleId, GpsTrace.NOTHING);
        boolean newest = position != null
                && (old.fix() == null || position.recordedAt().isAfter(old.fix().at()));
        traces.put(vehicleId, new GpsTrace(now,
                newest ? new GpsTrace.Fix(position.recordedAt(), position.lat(), position.lon()) : old.fix(),
                ignition == null ? old.ignition() : ignition,
                old.phoneNear(), old.coverFrom(), old.coverUntil()));
    }

    @Override
    public void savePhone(UUID vehicleId, GpsTrace trace) {
        traces.put(vehicleId, trace);
    }

    @Override
    public void forgetPhone(UUID vehicleId) {
        traces.computeIfPresent(vehicleId, (id, old) ->
                new GpsTrace(old.seenAt(), old.fix(), old.ignition(), null, old.coverFrom(), old.coverUntil()));
    }
}
