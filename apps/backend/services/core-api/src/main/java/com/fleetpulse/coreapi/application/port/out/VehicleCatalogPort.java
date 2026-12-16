package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleCatalogPort {
    List<VehicleSummary> findVisibleTo(String subject);

    default Optional<VehicleSummary> findVisibleById(String subject, UUID vehicleId) {
        return findVisibleTo(subject).stream()
                .filter(vehicle -> vehicle.id().equals(vehicleId))
                .findFirst();
    }
}
