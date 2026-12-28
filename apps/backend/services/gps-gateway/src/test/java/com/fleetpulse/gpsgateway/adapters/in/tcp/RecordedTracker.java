package com.fleetpulse.gpsgateway.adapters.in.tcp;

import com.fleetpulse.gpsgateway.application.port.out.FindDeviceByImeiPort;
import com.fleetpulse.gpsgateway.application.port.out.SaveSosPort;
import com.fleetpulse.gpsgateway.application.usecase.InMemoryGpsTraces;
import com.fleetpulse.gpsgateway.application.usecase.IngestTrackerDataUseCase;
import com.fleetpulse.gpsgateway.application.usecase.PressPanicButtonUseCase;
import com.fleetpulse.gpsgateway.domain.device.DeviceIdentity;
import com.fleetpulse.gpsgateway.domain.device.DeviceStatus;
import com.fleetpulse.gpsgateway.domain.device.Plan;
import com.fleetpulse.gpsgateway.domain.position.Position;
import com.fleetpulse.gpsgateway.domain.sos.PhoneSos;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** The real use case with one registered IMEI; it keeps what reaches the publish ports. */
final class RecordedTracker {
    final List<Position> positions = new ArrayList<>();
    final List<DeviceStatus> statuses = new ArrayList<>();
    /** The SOS of the panic button; without a position the value is empty. */
    final List<Optional<Position>> panics = new ArrayList<>();
    private final FindDeviceByImeiPort devices = imei -> Gt06Packets.IMEI.equals(imei)
            ? Optional.of(new DeviceIdentity(UUID.randomUUID(), UUID.randomUUID(), Plan.FLEET, "GT06"))
            : Optional.empty();
    private final Clock clock = Clock.fixed(Instant.parse("2026-12-15T03:36:00Z"), ZoneOffset.UTC);
    final IngestTrackerDataUseCase useCase = new IngestTrackerDataUseCase(
            devices,
            vehicleId -> null,
            (device, position, movement) -> positions.add(position),
            (device, status) -> statuses.add(status),
            (device, position, expiresAt) -> { },
            new InMemoryGpsTraces(),
            clock);
    final PressPanicButtonUseCase panicButton = new PressPanicButtonUseCase(devices, new SaveSosPort() {
        @Override
        public void save(UUID vehicleId, PhoneSos sos) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void savePanicButton(UUID vehicleId, Instant pressedAt, @Nullable Position position) {
            panics.add(Optional.ofNullable(position));
        }
    }, clock);
}
