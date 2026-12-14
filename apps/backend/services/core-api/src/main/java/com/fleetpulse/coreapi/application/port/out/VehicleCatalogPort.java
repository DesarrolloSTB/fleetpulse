package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.List;

public interface VehicleCatalogPort {
    List<VehicleSummary> findVisibleTo(String subject);
}
