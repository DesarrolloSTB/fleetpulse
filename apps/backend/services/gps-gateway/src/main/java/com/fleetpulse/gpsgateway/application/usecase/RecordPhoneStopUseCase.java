package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.backup.GpsTrace;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Stop time sent by a linked phone. The token is checked before the time is stored. */
public class RecordPhoneStopUseCase {
    private final TrackerTokenPort tokens;
    private final RecordStopPort stops;
    private final GpsTracePort traces;

    public RecordPhoneStopUseCase(TrackerTokenPort tokens, RecordStopPort stops, GpsTracePort traces) {
        this.tokens = tokens;
        this.stops = stops;
        this.traces = traces;
    }

    public void execute(String imei, @Nullable String token, @Nullable Instant stoppedAt) {
        DeviceIdentity device = tokens.findDevice(imei, token)
                .orElseThrow(TrackerUnauthorizedException::new);
        if (stoppedAt == null) {
            throw new InvalidPositionException("stoppedAt is required");
        }
        if (device.backup()) {
            GpsTrace trace = traces.find(device.vehicleId());
            traces.savePhone(device.vehicleId(), trace.phone().forgotten());
            traces.phoneSeen(device.vehicleId(), null, false);
            // The vehicle still has its GPS: only the phone stopped.
            if (!trace.phoneInUse()) {
                return;
            }
        }
        stops.recordStop(device, stoppedAt);
    }
}
