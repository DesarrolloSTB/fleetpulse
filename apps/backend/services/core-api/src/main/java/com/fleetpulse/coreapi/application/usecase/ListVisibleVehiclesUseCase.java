package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.VehicleState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class ListVisibleVehiclesUseCase {
    private final VehicleCatalogPort vehicleCatalog;
    private final LiveStatePort liveStatePort;
    private final Clock clock;

    public ListVisibleVehiclesUseCase(
            VehicleCatalogPort vehicleCatalog,
            LiveStatePort liveStatePort,
            Clock clock) {
        this.vehicleCatalog = vehicleCatalog;
        this.liveStatePort = liveStatePort;
        this.clock = clock;
    }

    public List<VehicleWithLiveState> execute(String subject) {
        return execute(subject, VehicleState.ACTIVE);
    }

    public List<VehicleWithLiveState> execute(String subject, VehicleState state) {
        Instant now = Instant.now(clock);
        return vehicleCatalog.findVisibleTo(subject, state).stream()
                .map(vehicle -> state == VehicleState.ACTIVE
                        ? withLiveState(vehicle, now)
                        : new VehicleWithLiveState(vehicle, null))
                .toList();
    }

    public Optional<VehicleWithLiveState> findById(String subject, UUID vehicleId) {
        Instant now = Instant.now(clock);
        return vehicleCatalog.findVisibleById(subject, vehicleId)
                .map(vehicle -> withLiveState(vehicle, now));
    }

    private VehicleWithLiveState withLiveState(VehicleSummary vehicle, Instant now) {
        boolean onlyPhone = "PHONE".equals(vehicle.device().type());
        return new VehicleWithLiveState(
                vehicle,
                liveStatePort.findLiveState(vehicle.id(), now).orElse(null),
                onlyPhone ? null : liveStatePort.findDevices(vehicle.id(), now).orElse(null));
    }
}
