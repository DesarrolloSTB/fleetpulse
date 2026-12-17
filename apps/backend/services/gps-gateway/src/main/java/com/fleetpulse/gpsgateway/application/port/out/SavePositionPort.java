package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Instant;

/** Position history; the store deletes the position at {@code expiresAt}. */
public interface SavePositionPort {
    void save(DeviceIdentity device, Position position, Instant expiresAt);
}
