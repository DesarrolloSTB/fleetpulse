package com.fleetpulse.coreapi.application.usecase;

import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.domain.trip.Place;
import com.fleetpulse.coreapi.domain.trip.RouteFacts;
import com.fleetpulse.coreapi.domain.trip.RouteProgress;
import com.fleetpulse.coreapi.domain.trip.Trip;
import com.fleetpulse.coreapi.domain.trip.TripRoute;
import com.fleetpulse.coreapi.domain.trip.TripStatus;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class MonitorTripsUseCaseTest {
    private final TripPort trips = mock(TripPort.class);
    private final LiveStatePort positions = mock(LiveStatePort.class);
    private final OffsetDateTime now = OffsetDateTime.parse("2026-12-01T12:00:00Z");
    private final MonitorTripsUseCase monitor = new MonitorTripsUseCase(trips, positions,
            Clock.fixed(now.toInstant(), ZoneOffset.UTC));

    @ParameterizedTest
    @EnumSource(value = VehicleStatus.class, names = {"ONLINE", "NO_SIGNAL", "PARKED"})
    void onlyParkedVehiclesUseAnOldPosition(VehicleStatus status) {
        var trip = activeTrip();
        when(trips.active()).thenReturn(List.of(trip));
        report(trip, status, 3, 0);
        monitor.execute();
        verify(trips, times(status == VehicleStatus.PARKED ? 1 : 0)).change(eq(trip.id()), any());
        verify(trips).endOldArrivals(now.minusHours(24));
    }

    @Test
    void missingPositionAndFreshPositionAwayFromDestinationChangeNothing() {
        var missing = activeTrip();
        var away = activeTrip();
        when(trips.active()).thenReturn(List.of(missing, away));
        report(away, VehicleStatus.ONLINE, 0, 1);
        monitor.execute();
        verify(positions).findLiveState(missing.vehicleId(), now.toInstant());
        verify(positions).findLiveState(away.vehicleId(), now.toInstant());
        verify(trips, never()).change(any(), any());
    }

    @Test
    void oneFailureDoesNotSkipTheNextTrip() {
        var first = activeTrip();
        var second = activeTrip();
        when(trips.active()).thenReturn(List.of(first, second));
        when(positions.findLiveState(first.vehicleId(), now.toInstant())).thenThrow(new IllegalStateException());
        report(second, VehicleStatus.ONLINE, 0, 0);
        monitor.execute();
        verify(trips).change(eq(second.id()), any());
    }

    private Trip activeTrip() {
        var route = new TripRoute(UUID.randomUUID(), null, false, null, null, new Place(null, 1, 0),
                new Place(null, 0, 0), RouteProgress.PLANNED, RouteFacts.NONE);
        return new Trip(UUID.randomUUID(), UUID.randomUUID(), "A", TripStatus.PLANNED, now, null, null, null,
                List.of(route)).start(now);
    }

    private void report(Trip trip, VehicleStatus status, int ageMinutes, double lat) {
        var recorded = now.minusMinutes(ageMinutes).toInstant();
        var point = new LiveState(lat, 0, null, null, null, recorded, status != VehicleStatus.PARKED, status,
                null, recorded, null, null, null, null, null);
        when(positions.findLiveState(trip.vehicleId(), now.toInstant())).thenReturn(Optional.of(point));
        when(trips.change(eq(trip.id()), any())).thenAnswer(call -> call.<UnaryOperator<Trip>>getArgument(1).apply(trip));
    }
}
