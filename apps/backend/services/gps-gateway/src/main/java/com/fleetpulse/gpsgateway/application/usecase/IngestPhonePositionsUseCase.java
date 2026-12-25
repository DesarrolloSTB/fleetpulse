package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Positions uploaded by a linked phone. The whole batch is validated before any point is published. */
public class IngestPhonePositionsUseCase {
    public static final int MAX_POSITIONS = 500;

    private final TrackerTokenPort tokens;
    private final IngestTrackerDataUseCase tracker;
    private final GpsTracePort traces;
    private final Clock clock;

    public IngestPhonePositionsUseCase(TrackerTokenPort tokens, IngestTrackerDataUseCase tracker,
                                       GpsTracePort traces, Clock clock) {
        this.tokens = tokens;
        this.tracker = tracker;
        this.traces = traces;
        this.clock = clock;
    }

    /**
     * The battery is null in the versions of the app that do not send it.
     *
     * @return false when the GPS of the vehicle works and the phone is only on standby (FTW-289)
     */
    public boolean execute(String imei, @Nullable String token, List<Position> positions, @Nullable Integer battery) {
        DeviceIdentity device = tokens.findDevice(imei, token)
                .orElseThrow(TrackerUnauthorizedException::new);
        if (positions.isEmpty() || positions.size() > MAX_POSITIONS) {
            throw new InvalidPositionException("Batch must contain between 1 and " + MAX_POSITIONS + " positions");
        }
        Instant now = Instant.now(clock);
        for (Position position : positions) {
            position.notAfter(now);
        }
        List<Position> needed = device.backup() ? withoutGps(device, positions) : positions;
        for (Position position : needed) {
            tracker.position(device, position);
        }
        boolean inUse = needed.contains(positions.getLast());
        if (battery != null && inUse) {
            tracker.status(device, new DeviceStatus(null, battery, null));
        }
        return inUse;
    }

    /** Only the points of the time when the GPS was silent. */
    private List<Position> withoutGps(DeviceIdentity device, List<Position> positions) {
        GpsTrace trace = traces.find(device.vehicleId());
        List<Position> needed = new ArrayList<>();
        for (Position position : positions) {
            trace = trace.check(position);
            if (trace.coveredAt(position.recordedAt())) {
                needed.add(position);
            }
        }
        traces.savePhone(device.vehicleId(), trace);
        return needed;
    }
}
