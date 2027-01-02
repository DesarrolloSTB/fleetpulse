package com.fleetpulse.coreapi.application.usecase;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.trip.LineString;
import com.fleetpulse.coreapi.domain.trip.RouteAhead;
import com.fleetpulse.coreapi.domain.vehicle.LiveState;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatus;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExpectArrivalsUseCaseTest {
    private static final LineString ROAD = new LineString(List.of(List.of(0.0, 0.0), List.of(1.0, 0.0), List.of(2.0, 0.0)));
    private final TripPort trips = mock(TripPort.class);
    private final LiveStatePort positions = mock(LiveStatePort.class);
    private final VehicleHistoryPort history = mock(VehicleHistoryPort.class);
    private final OffsetDateTime now = OffsetDateTime.parse("2027-01-02T12:00:00Z");
    private final ExpectArrivalsUseCase expect = new ExpectArrivalsUseCase(trips, positions, history,
            Clock.fixed(now.toInstant(), ZoneOffset.UTC));
    private final RouteAhead route = route(now.minusHours(5));

    @BeforeEach
    void oneTrip() {
        when(trips.onTheWay()).thenReturn(List.of(route));
    }

    @Test
    void theArrivalIsNowAndTheTimeLeft() {
        report(route, VehicleStatus.ONLINE, 0, 0);
        expect.execute();
        // Half of a road of 240 minutes.
        verify(trips).expectArrival(route.id(), now.plusHours(2));
    }

    @Test
    void theRealSpeedIsTheOneOfTheLastTwoHours() {
        var recent = route(now.minusMinutes(30));
        when(trips.onTheWay()).thenReturn(List.of(route, recent));
        report(route, VehicleStatus.ONLINE, 0, 0);
        report(recent, VehicleStatus.ONLINE, 0, 0);
        expect.execute();
        verify(history).stream(eq(route.accountId()), eq(route.vehicleId()), eq(now.minusHours(2).toInstant()),
                eq(now.toInstant()), eq(now.toInstant()), any());
        verify(history).stream(eq(recent.accountId()), eq(recent.vehicleId()), eq(now.minusMinutes(30).toInstant()),
                eq(now.toInstant()), eq(now.toInstant()), any());
    }

    @Test
    void nothingIsExpectedWithoutSignal() {
        report(route, VehicleStatus.NO_SIGNAL, 10, 0);
        expect.execute();
        verify(trips).expectArrival(route.id(), null);
    }

    @Test
    void nothingIsExpectedFarFromTheRoad() {
        report(route, VehicleStatus.ONLINE, 0, 0.01);
        expect.execute();
        verify(trips).expectArrival(route.id(), null);
    }

    @Test
    void aVehicleWithoutPositionsDoesNotStopTheNextOne() {
        var broken = route(now);
        when(trips.onTheWay()).thenReturn(List.of(broken, route));
        report(broken, VehicleStatus.ONLINE, 0, 0);
        report(route, VehicleStatus.PARKED, 30, 0);
        doThrow(new IllegalStateException()).when(history).stream(eq(broken.accountId()), any(), any(), any(), any(), any());
        expect.execute();
        verify(trips).expectArrival(route.id(), now.plusHours(2));
    }

    private static RouteAhead route(OffsetDateTime startedAt) {
        return new RouteAhead(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), startedAt, ROAD, 240.0);
    }

    /** In the middle of the road, or north of it. */
    private void report(RouteAhead route, VehicleStatus status, int ageMinutes, double lat) {
        var recorded = now.minusMinutes(ageMinutes).toInstant();
        when(positions.findLiveState(route.vehicleId(), now.toInstant())).thenReturn(Optional.of(new LiveState(lat, 1, null,
                null, null, recorded, true, status, null, recorded, null, null, null, null, null)));
    }
}
