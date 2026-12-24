package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;

/** Engine, battery and power of a device, reported without a new position. */
public interface PublishStatusPort {
    void publishStatus(DeviceIdentity device, DeviceStatus status);
}
