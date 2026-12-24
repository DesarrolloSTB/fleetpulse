package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.RecordStopPort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** Stop time sent by a linked phone. The token is checked before the time is stored. */
public class RecordPhoneStopUseCase {
    private final TrackerTokenPort tokens;
    private final RecordStopPort stops;

    public RecordPhoneStopUseCase(TrackerTokenPort tokens, RecordStopPort stops) {
        this.tokens = tokens;
        this.stops = stops;
    }

    public void execute(String imei, @Nullable String token, @Nullable Instant stoppedAt) {
        DeviceIdentity device = tokens.findDevice(imei, token)
                .orElseThrow(TrackerUnauthorizedException::new);
        if (stoppedAt == null) {
            throw new InvalidPositionException("stoppedAt is required");
        }
        stops.recordStop(device, stoppedAt);
    }
}
