package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishIgnitionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;

/** Data of a hardware tracker. It only accepts the IMEI of a registered device. */
public class IngestTrackerDataUseCase {
    private final FindDeviceByImeiPort devices;
    private final PublishPositionPort positions;
    private final PublishIgnitionPort ignitions;
    private final Clock clock;

    public IngestTrackerDataUseCase(
            FindDeviceByImeiPort devices,
            PublishPositionPort positions,
            PublishIgnitionPort ignitions,
            Clock clock) {
        this.devices = devices;
        this.positions = positions;
        this.ignitions = ignitions;
        this.clock = clock;
    }

    public DeviceIdentity identify(String imei) {
        return devices.findByImei(imei).orElseThrow(() -> new UnknownImeiException(imei));
    }

    public void position(Position position) {
        Position valid = position.notAfter(Instant.now(clock));
        positions.publish(identify(valid.imei()), valid);
    }

    public void ignition(String imei, boolean ignition) {
        ignitions.publishIgnition(identify(imei), ignition);
    }
}
