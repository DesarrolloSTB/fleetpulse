package com.fleetpulse.gpsgateway.adapters.out.publish;

import com.fleetpulse.gpsgateway.application.port.out.PublishIgnitionPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Position;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

// shortcut: the data is only logged, nothing is stored. FTW-172 replaces this adapter with the
// Redis live state and the MongoDB history.
@Component
class LogPositionPublisher implements PublishPositionPort, PublishIgnitionPort {
    private static final Logger log = LoggerFactory.getLogger(LogPositionPublisher.class);

    @Override
    public void publish(DeviceIdentity device, Position position) {
        log.debug("Position for vehicle {} at {}: {},{} ignition={}", device.vehicleId(), position.recordedAt(),
                position.lat(), position.lon(), position.ignition());
    }

    @Override
    public void publishIgnition(DeviceIdentity device, boolean ignition) {
        log.debug("Ignition for vehicle {}: {}", device.vehicleId(), ignition);
    }
}
