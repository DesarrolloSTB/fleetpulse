package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishIgnitionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;

/** Data of a tracker or a phone. It only accepts the IMEI of a registered device. */
public class IngestTrackerDataUseCase {
    private final FindDeviceByImeiPort devices;
    private final PublishPositionPort positions;
    private final PublishIgnitionPort ignitions;
    private final SavePositionPort history;
    private final Clock clock;

    public IngestTrackerDataUseCase(
            FindDeviceByImeiPort devices,
            PublishPositionPort positions,
            PublishIgnitionPort ignitions,
            SavePositionPort history,
            Clock clock) {
        this.devices = devices;
        this.positions = positions;
        this.ignitions = ignitions;
        this.history = history;
        this.clock = clock;
    }

    public DeviceIdentity identify(String imei) {
        return devices.findByImei(imei).orElseThrow(() -> new UnknownImeiException(imei));
    }

    /** Updates the live map and saves the history, unless the plan no longer keeps a position that old. */
    public void position(Position position) {
        Instant now = Instant.now(clock);
        Position valid = position.notAfter(now);
        publish(identify(valid.imei()), valid, now);
    }

    /** Same as {@link #position(Position)} for a device already identified, such as a linked phone. */
    public void position(DeviceIdentity device, Position position) {
        Instant now = Instant.now(clock);
        publish(device, position.notAfter(now), now);
    }

    private void publish(DeviceIdentity device, Position valid, Instant now) {
        positions.publish(device, valid);
        Instant expiresAt = device.plan().expiryOf(valid.recordedAt());
        if (expiresAt.isAfter(now)) {
            history.save(device, valid, expiresAt);
        }
    }

    public void ignition(String imei, boolean ignition) {
        ignitions.publishIgnition(identify(imei), ignition);
    }
}
