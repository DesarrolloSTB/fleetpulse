package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.*;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import com.fleetpulse.coreapi.domain.vehicle.VehicleSummary;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class GetVehicleHistoryUseCaseTest {
    private final Instant now = Instant.parse("2026-12-21T02:00:00Z");
    private final UUID account = UUID.randomUUID(), vehicle = UUID.randomUUID();
    private final UserProfilePort profiles = mock();
    private final VehicleCatalogPort catalog = mock();
    private final VehicleHistoryPort history = mock();
    private final GetVehicleHistoryUseCase useCase = new GetVehicleHistoryUseCase(profiles, catalog, history,
            Clock.fixed(now, ZoneOffset.UTC));

    private void profile(Plan plan, String role) {
        when(profiles.findBySubject("user")).thenReturn(Optional.of(new UserProfile(
                UUID.randomUUID(), account, "User", role, plan, null, false)));
    }

    @ParameterizedTest
    @EnumSource(Plan.class)
    void readsFromOldestMidnightThroughNow(Plan plan) {
        profile(plan, "VEHICLE_OWNER");
        when(catalog.findVisibleById("user", vehicle)).thenReturn(Optional.of(mock(VehicleSummary.class)));
        Instant tomorrow = Instant.parse("2026-12-21T05:00:00Z");
        Instant oldest = tomorrow.minus(Duration.ofDays(plan.historyDays()));
        useCase.execute("user", vehicle, oldest.plusNanos(999999), tomorrow.plusNanos(1));
        verify(history).read(account, vehicle, oldest, now.plusMillis(1), now, GetVehicleHistoryUseCase.MAX_POINTS + 1);
        rejected(oldest.minusMillis(1), now, "HISTORY_OUTSIDE_PLAN");
        rejected(now, now, "INVALID_HISTORY_RANGE");
        rejected(now, oldest, "INVALID_HISTORY_RANGE");
        rejected(now.plusMillis(1), tomorrow, "INVALID_HISTORY_RANGE");
        rejected(oldest, tomorrow.plusMillis(1), "INVALID_HISTORY_RANGE");
    }

    @Test
    void checksRoleBeforeVisibility() {
        rejected(now, now, "NO_ACCOUNT");
        profile(Plan.FLEET, "DRIVER");
        rejected(now, now, "HISTORY_FORBIDDEN");
        verifyNoInteractions(catalog);
        profile(Plan.FLEET, "VEHICLE_OWNER");
        rejected(now, now, "VEHICLE_NOT_FOUND");
        verifyNoInteractions(history);
    }

    private void rejected(Instant from, Instant to, String code) {
        assertThatThrownBy(() -> useCase.execute("user", vehicle, from, to))
                .isInstanceOf(GetVehicleHistoryUseCase.HistoryRejected.class).hasMessage(code);
    }
}
