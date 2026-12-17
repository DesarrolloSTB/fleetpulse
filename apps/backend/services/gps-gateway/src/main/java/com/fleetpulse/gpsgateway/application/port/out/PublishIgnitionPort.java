package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;

/** Engine on or off, reported without a new position. */
public interface PublishIgnitionPort {
    void publishIgnition(DeviceIdentity device, boolean ignition);
}
