package com.fleetpulse.assistant.domain.mcp;

import java.util.UUID;

/** Read-only operational snapshot of one visible active vehicle in PostgreSQL. */
public record VehicleSnapshot(
        UUID id,
        String plate,
        String type,
        String model,
        String engineState,
        String doorsState,
        boolean watch,
        Integer speedLimit,
        String deviceType,
        String installationStatus) {
}
