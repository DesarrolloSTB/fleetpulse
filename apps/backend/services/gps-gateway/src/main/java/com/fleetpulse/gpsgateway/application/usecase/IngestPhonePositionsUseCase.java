package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;

/** Positions uploaded by a linked phone. The whole batch is validated before any point is published. */
public class IngestPhonePositionsUseCase {
    public static final int MAX_POSITIONS = 500;

    private final TrackerTokenPort tokens;
    private final IngestTrackerDataUseCase tracker;
    private final Clock clock;

    public IngestPhonePositionsUseCase(TrackerTokenPort tokens, IngestTrackerDataUseCase tracker, Clock clock) {
        this.tokens = tokens;
        this.tracker = tracker;
        this.clock = clock;
    }

    /** The battery is null in the versions of the app that do not send it. */
    public void execute(String imei, @Nullable String token, List<Position> positions, @Nullable Integer battery) {
        DeviceIdentity device = tokens.findDevice(imei, token)
                .orElseThrow(TrackerUnauthorizedException::new);
        if (positions.isEmpty() || positions.size() > MAX_POSITIONS) {
            throw new InvalidPositionException("Batch must contain between 1 and " + MAX_POSITIONS + " positions");
        }
        Instant now = Instant.now(clock);
        for (Position position : positions) {
            position.notAfter(now);
        }
        for (Position position : positions) {
            tracker.position(device, position);
        }
        if (battery != null) {
            tracker.status(device, new DeviceStatus(null, battery, null));
        }
    }
}
