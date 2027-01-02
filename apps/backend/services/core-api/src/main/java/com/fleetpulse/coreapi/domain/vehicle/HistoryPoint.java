package com.fleetpulse.coreapi.domain.vehicle;

import java.math.BigDecimal;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

public record HistoryPoint(BigDecimal lat, BigDecimal lon, Instant recordedAt,
                           @Nullable BigDecimal speed, @Nullable BigDecimal heading,
                           @Nullable Boolean ignition) {
}
