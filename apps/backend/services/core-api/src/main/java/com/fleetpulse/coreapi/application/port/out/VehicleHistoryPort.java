package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface VehicleHistoryPort {
    List<HistoryPoint> read(UUID account, UUID vehicle, Instant from, Instant to, Instant now, int limit);
}
