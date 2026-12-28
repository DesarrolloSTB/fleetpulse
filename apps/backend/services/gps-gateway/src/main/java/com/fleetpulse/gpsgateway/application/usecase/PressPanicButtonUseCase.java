package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.SaveSosPort;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/** SOS from the panic button of the tracker. core-api opens its alert from the saved row (FTW-278). */
public class PressPanicButtonUseCase {
    private final FindDeviceByImeiPort devices;
    private final SaveSosPort events;
    private final Clock clock;

    public PressPanicButtonUseCase(FindDeviceByImeiPort devices, SaveSosPort events, Clock clock) {
        this.devices = devices;
        this.events = events;
        this.clock = clock;
    }

    /** A tracker without GPS signal or with a wrong clock can still ask for help: the time is the one of the server. */
    public void execute(String imei, @Nullable Position position) {
        var device = devices.findByImei(imei).orElseThrow(() -> new UnknownImeiException(imei));
        Instant now = clock.instant();
        Instant pressedAt = position == null || position.recordedAt().isAfter(now) ? now : position.recordedAt();
        events.savePanicButton(device.vehicleId(), pressedAt, position);
    }
}
