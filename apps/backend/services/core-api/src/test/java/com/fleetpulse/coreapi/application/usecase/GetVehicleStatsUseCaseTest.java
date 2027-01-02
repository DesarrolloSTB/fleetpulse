package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.application.port.out.VehicleCatalogPort;
import com.fleetpulse.coreapi.application.port.out.VehicleHistoryPort;
import com.fleetpulse.coreapi.application.usecase.GetVehicleStatsUseCase.Reason;
import com.fleetpulse.coreapi.application.usecase.GetVehicleStatsUseCase.StatsRejected;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.HistoryPoint;
import com.fleetpulse.coreapi.domain.vehicle.VehicleDailyStats;
import com.fleetpulse.coreapi.domain.vehicle.VehicleStatsCalculator;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;

class GetVehicleStatsUseCaseTest {

    // 2026-12-20T18:00:00Z = 2026-12-20 13:00 Guayaquil
    private static final Instant NOW = Instant.parse("2026-12-20T18:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();

    private final UserProfilePort profiles = mock();
    private final VehicleCatalogPort vehicles = mock();
    private final VehicleHistoryPort history = mock();
    private final AlertPort alerts = mock();
    private final GetVehicleStatsUseCase useCase = new GetVehicleStatsUseCase(
            profiles, vehicles, history, alerts, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void rejectsDriverAndHiddenVehicleAndBadRange() {
        when(profiles.findBySubject("drv")).thenReturn(Optional.of(profile("DRIVER", Plan.FLEET)));
        assertThatThrownBy(() -> useCase.execute("drv", VEHICLE, TODAY, TODAY))
                .isInstanceOfSatisfying(StatsRejected.class, e -> assertThat(e.reason).isEqualTo(Reason.STATS_FORBIDDEN));

        when(profiles.findBySubject("own")).thenReturn(Optional.of(profile("VEHICLE_OWNER", Plan.FLEET)));
        when(vehicles.findVisibleById("own", VEHICLE)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.execute("own", VEHICLE, TODAY, TODAY))
                .isInstanceOfSatisfying(StatsRejected.class, e -> assertThat(e.reason).isEqualTo(Reason.VEHICLE_NOT_FOUND));

        when(vehicles.findVisibleById("own", VEHICLE)).thenReturn(Optional.of(mock(VehicleSummary.class)));
        assertThatThrownBy(() -> useCase.execute("own", VEHICLE, TODAY, TODAY.minusDays(1)))
                .isInstanceOfSatisfying(StatsRejected.class, e -> assertThat(e.reason).isEqualTo(Reason.INVALID_STATS_RANGE));
    }

    @Test
    void rangeOutsidePlanOrInFutureReturnsEmptyNot403() {
        when(profiles.findBySubject("adm")).thenReturn(Optional.of(profile("ACCOUNT_ADMIN", Plan.PERSONAL))); // 7 days
        when(vehicles.findVisibleById("adm", VEHICLE)).thenReturn(Optional.of(mock(VehicleSummary.class)));

        // Personal plan allows 7 days: TODAY-6 .. TODAY. Asking for TODAY-10 .. TODAY-7 is empty.
        assertThat(useCase.execute("adm", VEHICLE, TODAY.minusDays(10), TODAY.minusDays(7))).isEmpty();
        assertThat(useCase.execute("adm", VEHICLE, TODAY.plusDays(1), TODAY.plusDays(3))).isEmpty();
        verify(history, never()).stream(any(), any(), any(), any(), any(), any());
        verify(alerts, never()).countByVehiclePerDay(any(), any(), any(), any(), any());
    }

    @Test
    void clipsPartialRangeToPlanAndTodayAndCombinesPositionsAndAlerts() {
        when(profiles.findBySubject("adm")).thenReturn(Optional.of(profile("ACCOUNT_ADMIN", Plan.PERSONAL))); // 7 days
        when(vehicles.findVisibleById("adm", VEHICLE)).thenReturn(Optional.of(mock(VehicleSummary.class)));

        LocalDate oldestAllowed = TODAY.minusDays(6); // 2026-12-14
        Instant expectedFrom = oldestAllowed.atStartOfDay(VehicleStatsCalculator.ZONE).toInstant();
        Instant expectedTo = NOW.plusMillis(1);

        doAnswer(inv -> {
            Consumer<HistoryPoint> c = inv.getArgument(5);
            c.accept(new HistoryPoint(BigDecimal.valueOf(-0.2), BigDecimal.valueOf(-78.5),
                    expectedFrom.plusSeconds(60), BigDecimal.valueOf(50), null, null));
            return null;
        }).when(history).stream(eq(ACCOUNT), eq(VEHICLE), eq(expectedFrom), eq(expectedTo), eq(NOW), any());

        when(alerts.countByVehiclePerDay(ACCOUNT, VEHICLE, expectedFrom, expectedTo, VehicleStatsCalculator.ZONE))
                .thenReturn(Map.of(TODAY, 3));

        List<VehicleDailyStats> result = useCase.execute("adm", VEHICLE, TODAY.minusDays(20), TODAY.plusDays(5));
        assertThat(result).containsExactly(
                new VehicleDailyStats(oldestAllowed, 0.0, 0.0, null, 50.0, 0, true, null, null),
                new VehicleDailyStats(TODAY, 0.0, 0.0, null, 0.0, 3, false, null, null));
    }

    private static UserProfile profile(String role, Plan plan) {
        return new UserProfile(UUID.randomUUID(), ACCOUNT, "User", role, plan, AccountStatus.ACTIVE, false);
    }
}
