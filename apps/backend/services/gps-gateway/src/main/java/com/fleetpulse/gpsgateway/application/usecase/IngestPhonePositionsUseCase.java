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

    /** The phone is not in use while the GPS works (FTW-289). The question is "Are you in the truck?" (FTW-352). */
    public record Result(boolean inUse, boolean question) {
    }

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
     * @return whether the phone gives the location, or its driver has to answer a question
     */
    public Result execute(String imei, @Nullable String token, List<Position> positions, @Nullable Integer battery) {
        DeviceIdentity device = tokens.findDevice(imei, token)
                .orElseThrow(TrackerUnauthorizedException::new);
        if (positions.isEmpty() || positions.size() > MAX_POSITIONS) {
            throw new InvalidPositionException("Batch must contain between 1 and " + MAX_POSITIONS + " positions");
        }
        Instant now = Instant.now(clock);
        for (Position position : positions) {
            position.notAfter(now);
        }
        GpsTrace trace = device.backup() ? traces.find(device.vehicleId()) : null;
        List<Position> needed = positions;
        if (trace != null) {
            needed = new ArrayList<>();
            for (Position position : positions) {
                trace = trace.check(position);
                if (trace.phone().coveredAt(position.recordedAt())) {
                    needed.add(position);
                }
            }
            traces.savePhone(device.vehicleId(), trace.phone());
            traces.phoneSeen(device.vehicleId(), now, trace.phone().isWith(trace));
        }
        for (Position position : needed) {
            tracker.position(device, position);
        }
        boolean inUse = needed.contains(positions.getLast());
        if (battery != null && inUse) {
            tracker.status(device, new DeviceStatus(null, battery, null));
        }
        return new Result(inUse, trace != null && trace.phone().asked() != null);
    }
}
