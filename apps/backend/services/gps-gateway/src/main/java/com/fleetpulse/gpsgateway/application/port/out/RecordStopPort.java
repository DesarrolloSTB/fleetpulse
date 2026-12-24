package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import java.time.Instant;

/** Stop time of a linked phone in the live state of the vehicle. */
public interface RecordStopPort {
    void recordStop(DeviceIdentity device, Instant stoppedAt);
}
