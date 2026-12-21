package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

public interface TrackerTokenPort {
    Optional<DeviceIdentity> findDevice(String deviceId, @Nullable String token);
}
