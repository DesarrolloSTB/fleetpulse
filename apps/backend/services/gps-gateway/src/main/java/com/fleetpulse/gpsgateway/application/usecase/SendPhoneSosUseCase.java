package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.SaveSosPort;
import com.fleetpulse.gpsgateway.application.port.out.TrackerTokenPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.time.Clock;
import org.jspecify.annotations.Nullable;

/** SOS from the notification of a linked phone. core-api opens its alert from the saved row (FTW-287). */
public class SendPhoneSosUseCase {
    private final TrackerTokenPort tokens;
    private final SaveSosPort events;
    private final Clock clock;

    public SendPhoneSosUseCase(TrackerTokenPort tokens, SaveSosPort events, Clock clock) {
        this.tokens = tokens;
        this.events = events;
        this.clock = clock;
    }

    public void execute(String imei, @Nullable String token, PhoneSos sos) {
        DeviceIdentity device = tokens.findDevice(imei, token)
                .orElseThrow(TrackerUnauthorizedException::new);
        events.save(device.vehicleId(), sos.notAfter(clock.instant()));
    }
}
