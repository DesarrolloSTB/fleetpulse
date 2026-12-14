package com.fleetpulse.gpsgateway.application.usecase;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.PublishPositionPort;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;

public class IngestOsmandPositionUseCase {
    private final FindDeviceByImeiPort devices;
    private final PublishPositionPort positions;
    private final Clock clock;

    public IngestOsmandPositionUseCase(
            FindDeviceByImeiPort devices,
            PublishPositionPort positions,
            Clock clock) {
        this.devices = devices;
        this.positions = positions;
        this.clock = clock;
    }

    public Position execute(
            String imei,
            double lat,
            double lon,
            long unixTimestamp,
            Double speedKnots,
            Double bearing) {
        Position position = Position.fromOsmand(
                imei, lat, lon, unixTimestamp, speedKnots, bearing, Instant.now(clock));
        DeviceIdentity device = devices.findByImei(position.imei())
                .orElseThrow(() -> new UnknownImeiException(position.imei()));
        positions.publish(device, position);
        return position;
    }
}
