package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.FindMovementPort;
import com.fleetpulse.gpsgateway.application.port.out.GpsTracePort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishStatusPort;
import com.fleetpulse.gpsgateway.application.port.out.SavePositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.position.Movement;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;

/** Data of a tracker or a phone. It only accepts the IMEI of a registered device. */
public class IngestTrackerDataUseCase {
    private final FindDeviceByImeiPort devices;
    private final FindMovementPort movements;
    private final PublishPositionPort positions;
    private final PublishStatusPort statuses;
    private final SavePositionPort history;
    private final GpsTracePort traces;
    private final Clock clock;

    public IngestTrackerDataUseCase(
            FindDeviceByImeiPort devices,
            FindMovementPort movements,
            PublishPositionPort positions,
            PublishStatusPort statuses,
            SavePositionPort history,
            GpsTracePort traces,
            Clock clock) {
        this.devices = devices;
        this.movements = movements;
        this.positions = positions;
        this.statuses = statuses;
        this.history = history;
        this.traces = traces;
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
        if (device.isGps()) {
            boolean covered = traces.find(device.vehicleId()).phone().coveredAt(valid.recordedAt());
            traces.gpsSeen(device.vehicleId(), now, valid, valid.ignition());
            // The phone already gave this part of the road: both together would count the distance twice.
            if (covered) {
                return;
            }
        }
        Movement last = movements.find(device.vehicleId());
        // Some phones send no speed: it comes from the distance and the time (FTW-314).
        Position complete = last == null || valid.speedKmh() != null ? valid : valid.withSpeed(last.speedTo(valid));
        positions.publish(device, complete, last == null ? Movement.first(valid) : last.next(valid));
        Instant expiresAt = device.plan().expiryOf(valid.recordedAt());
        if (expiresAt.isAfter(now)) {
            history.save(device, complete, expiresAt);
        }
    }

    public void status(String imei, DeviceStatus status) {
        status(identify(imei), status);
    }

    public void status(DeviceIdentity device, DeviceStatus status) {
        if (device.isGps()) {
            traces.gpsSeen(device.vehicleId(), Instant.now(clock), null, status.ignition());
        }
        statuses.publishStatus(device, status);
    }
}
