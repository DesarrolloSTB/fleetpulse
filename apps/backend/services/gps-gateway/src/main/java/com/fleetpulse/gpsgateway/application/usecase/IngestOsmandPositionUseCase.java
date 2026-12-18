package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;

/** Position of a phone in the OsmAnd format. After reading it, it follows the same rules as a tracker. */
public class IngestOsmandPositionUseCase {
    private final IngestTrackerDataUseCase tracker;
    private final Clock clock;

    public IngestOsmandPositionUseCase(IngestTrackerDataUseCase tracker, Clock clock) {
        this.tracker = tracker;
        this.clock = clock;
    }

    public void execute(
            String imei,
            double lat,
            double lon,
            long unixTimestamp,
            Double speedKnots,
            Double bearing) {
        tracker.position(Position.fromOsmand(
                imei, lat, lon, unixTimestamp, speedKnots, bearing, Instant.now(clock)));
    }
}
