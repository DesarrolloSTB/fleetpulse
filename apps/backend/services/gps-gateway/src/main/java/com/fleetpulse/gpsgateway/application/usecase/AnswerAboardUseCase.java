package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.backup.PhoneTrace;
import com.fleetpulse.gpsgateway.domain.backup.Place;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import org.jspecify.annotations.Nullable;

/** The driver answers "Are you in the truck?" (FTW-352). */
public class AnswerAboardUseCase {
    private final TrackerTokenPort tokens;
    private final IngestTrackerDataUseCase tracker;
    private final GpsTracePort traces;
    private final Clock clock;

    public AnswerAboardUseCase(TrackerTokenPort tokens, IngestTrackerDataUseCase tracker, GpsTracePort traces,
                               Clock clock) {
        this.tokens = tokens;
        this.tracker = tracker;
        this.traces = traces;
        this.clock = clock;
    }

    public void execute(String imei, @Nullable String token, @Nullable Boolean aboard) {
        DeviceIdentity device = tokens.findDevice(imei, token).orElseThrow(TrackerUnauthorizedException::new);
        if (aboard == null) {
            throw new InvalidPositionException("aboard is required");
        }
        PhoneTrace phone = traces.find(device.vehicleId()).phone();
        Place truck = phone.asked();
        // The GPS came back, and it knows better than the driver.
        if (truck == null) {
            return;
        }
        if (!aboard && phone.movedAfterQuestion()) {
            tracker.position(device,
                    new Position(imei, truck.lat(), truck.lon(), clock.instant(), 0.0, null, null));
        }
        // At the end: if the position fails, the phone sends the answer again.
        traces.savePhone(device.vehicleId(), phone.answered(aboard));
    }
}
