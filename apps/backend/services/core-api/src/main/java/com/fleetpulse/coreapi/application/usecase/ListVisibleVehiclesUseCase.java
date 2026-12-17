package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.domain.vehicle.VehicleWithLiveState;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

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
        Instant now = Instant.now(clock);
        return vehicleCatalog.findVisibleTo(subject).stream()
                .map(vehicle -> new VehicleWithLiveState(
                        vehicle,
                        liveStatePort.findLiveState(vehicle.id(), now).orElse(null)))
                .toList();
    }
}
