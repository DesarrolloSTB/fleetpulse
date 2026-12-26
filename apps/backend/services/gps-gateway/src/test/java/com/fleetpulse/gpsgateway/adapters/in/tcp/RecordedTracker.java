package com.fleetpulse.gpsgateway.adapters.in.tcp;

import com.fleetpulse.gpsgateway.application.usecase.InMemoryGpsTraces;
import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.Position;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The real use case with one registered IMEI; it keeps what reaches the publish ports. */
final class RecordedTracker {
    final List<Position> positions = new ArrayList<>();
    final List<DeviceStatus> statuses = new ArrayList<>();
    final IngestTrackerDataUseCase useCase = new IngestTrackerDataUseCase(
            imei -> Gt06Packets.IMEI.equals(imei)
                    ? Optional.of(new DeviceIdentity(
                            UUID.randomUUID(), UUID.randomUUID(), Plan.FLEET, "GT06")) : Optional.empty(),
            vehicleId -> null,
            (device, position, movement) -> positions.add(position),
            (device, status) -> statuses.add(status),
            (device, position, expiresAt) -> { },
            new InMemoryGpsTraces(),
            Clock.fixed(Instant.parse("2026-12-15T03:36:00Z"), ZoneOffset.UTC));
}
