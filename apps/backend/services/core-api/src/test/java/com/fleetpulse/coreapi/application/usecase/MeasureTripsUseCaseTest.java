package com.fleetpulse.coreapi.application.usecase;

import static org.mockito.AdditionalMatchers.eq;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.domain.trip.FinishedRoute;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.IntPredicate;
import org.junit.jupiter.api.Test;

class MeasureTripsUseCaseTest {
    private static final double KM_PER_HUNDREDTH = 1.11195;

    private final TripPort trips = mock(TripPort.class);
    private final VehicleHistoryPort history = mock(VehicleHistoryPort.class);
    /** 23:30 in Ecuador, so a trip of one hour also ends on the next day. */
    private final OffsetDateTime start = OffsetDateTime.parse("2026-12-02T04:30:00Z");
    private final OffsetDateTime now = start.plusMinutes(65);
    private final MeasureTripsUseCase measure = new MeasureTripsUseCase(trips, history,
            Clock.fixed(now.toInstant(), ZoneOffset.UTC));

    @Test
    void aStopIsNotTimeMoving() {
        var route = arrived();
        positions(route, minute -> minute >= 5 && minute < 25);
        measure.execute();
        verify(trips).measured(eq(route.id()), eq(40 * KM_PER_HUNDREDTH, 2.3), eq(40.0, 1.1));
    }

    @Test
    void aTripWithoutPositionsHasNoTotals() {
        var route = arrived();
        measure.execute();
        verify(trips).measured(route.id(), null, null);
    }

    @Test
    void oneFailureDoesNotSkipTheNextTrip() {
        var broken = arrived();
        var next = new FinishedRoute(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), start, start.plusHours(1));
        when(trips.toMeasure(now.minusMinutes(5))).thenReturn(List.of(broken, next));
        doThrow(new IllegalStateException()).when(history).stream(any(), eq(broken.vehicleId()), any(), any(), any(), any());
        measure.execute();
        verify(trips, never()).measured(eq(broken.id()), any(), any());
        verify(trips).measured(next.id(), null, null);
    }

    private FinishedRoute arrived() {
        var route = new FinishedRoute(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), start, start.plusHours(1));
        when(trips.toMeasure(now.minusMinutes(5))).thenReturn(List.of(route));
        return route;
    }

    /** One position per minute, 1.1 km from the previous one unless the vehicle is stopped. */
    private void positions(FinishedRoute route, IntPredicate stopped) {
        doAnswer(call -> {
            Consumer<HistoryPoint> accept = call.getArgument(5);
            double lat = 0;
            for (int minute = 0; minute <= 60; minute++) {
                boolean still = stopped.test(minute);
                accept.accept(new HistoryPoint(BigDecimal.valueOf(lat), BigDecimal.ZERO,
                        start.plusMinutes(minute).toInstant(), BigDecimal.valueOf(still ? 0 : 66), null));
                if (!still) lat += 0.01;
            }
            return null;
        }).when(history).stream(eq(route.accountId()), eq(route.vehicleId()), eq(start.toInstant()),
                eq(start.plusHours(1).toInstant()), eq(now.toInstant()), any());
    }
}
