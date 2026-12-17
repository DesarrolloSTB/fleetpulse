package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.NewVehicle;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.util.UUID;

/** Stores new vehicles and answers the checks needed before saving one. */
public interface VehicleRegistryPort {
    int countByAccount(UUID accountId);

    boolean plateExists(String plate);

    boolean imeiExists(String imei);

    boolean isUserOfAccount(UUID userId, UUID accountId);

    VehicleSummary save(UUID accountId, NewVehicle vehicle);
}
