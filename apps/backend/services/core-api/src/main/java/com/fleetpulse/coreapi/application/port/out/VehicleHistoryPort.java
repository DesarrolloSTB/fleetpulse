package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

public interface VehicleHistoryPort {
    List<HistoryPoint> read(UUID account, UUID vehicle, Instant from, Instant to, Instant now, int limit);

    /** Same points as {@code read}, oldest first and without a limit, one at a time. */
    void stream(UUID account, UUID vehicle, Instant from, Instant to, Instant now, Consumer<HistoryPoint> consumer);
}
