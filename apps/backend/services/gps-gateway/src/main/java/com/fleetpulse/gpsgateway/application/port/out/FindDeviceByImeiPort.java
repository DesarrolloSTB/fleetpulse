package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import java.util.Optional;

public interface FindDeviceByImeiPort {
    Optional<DeviceIdentity> findByImei(String imei);
}
