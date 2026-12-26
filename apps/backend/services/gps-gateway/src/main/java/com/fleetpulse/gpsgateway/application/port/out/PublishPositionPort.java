package com.fleetpulse.gpsgateway.application.port.out;

import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Movement;
import com.fleetpulse.gpsgateway.domain.position.Position;

public interface PublishPositionPort {
    void publish(DeviceIdentity device, Position position, Movement movement);
}
