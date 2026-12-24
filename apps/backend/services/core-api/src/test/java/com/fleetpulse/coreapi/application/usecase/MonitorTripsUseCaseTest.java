package com.fleetpulse.coreapi.application.usecase;

import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripStatus;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class MonitorTripsUseCaseTest {
    private final TripPort trips = mock(TripPort.class);
    private final OffsetDateTime now = OffsetDateTime.parse("2026-12-01T12:00:00Z");

    @ParameterizedTest
    @CsvSource({
        "0, 0, 0, start",
        "2, 0, 0, wait",
        "3, 0, 0, arrive",
        "3, 1, 0, reset",
        "3, 0, 120, wait",
        "3, 0, -1, wait"
    })
    void observesOnlyFreshPositions(int dwellMinutes, double latitude, int ageSeconds, String action) {
        Trip trip = new Trip(UUID.randomUUID(), UUID.randomUUID(), "A", UUID.randomUUID(), "Customer",
                "{}", "{}", "{}", TripStatus.ACTIVE, now, now, null, null, false, 0, 0,
                dwellMinutes == 0 ? null : now.minusMinutes(dwellMinutes));
        var recorded = now.minusSeconds(ageSeconds).toInstant();
        LiveState point = new LiveState(latitude, 0, null, null, null, recorded, true, VehicleStatus.ONLINE, null, recorded,
                null, null);
        when(trips.active()).thenReturn(List.of(trip));
        new MonitorTripsUseCase(trips, (id, time) -> ageSeconds < 0 ? Optional.empty() : Optional.of(point),
                Clock.fixed(now.toInstant(), ZoneOffset.UTC)).execute();

        verify(trips).endOldArrivals(now.minusHours(24));
        verify(trips).active();
        if (!action.equals("wait")) verify(trips).observe(trip, point, !action.equals("reset"), action.equals("arrive"), now);
        verifyNoMoreInteractions(trips);
    }
}
