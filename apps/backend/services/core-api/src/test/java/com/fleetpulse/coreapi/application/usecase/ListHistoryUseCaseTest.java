package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.TripPort;
import com.fleetpulse.coreapi.application.port.out.UserProfilePort;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ListHistoryUseCaseTest {
    /** It is still December 20 in Guayaquil. */
    private static final Instant NOW = Instant.parse("2026-12-21T02:00:00Z");
    private static final LocalDate TODAY = LocalDate.parse("2026-12-20");
    private static final Instant TOMORROW = Instant.parse("2026-12-21T05:00:00Z");
    private final UserProfilePort profiles = mock();
    private final TripPort trips = mock();
    private final AlertPort alerts = mock();
    private final ListHistoryUseCase history =
            new ListHistoryUseCase(profiles, trips, alerts, Clock.fixed(NOW, ZoneOffset.UTC));

    @ParameterizedTest
    @CsvSource({"PERSONAL, 2026-12-14", "FLEET, 2026-11-21", "BUSINESS, 2026-09-22"})
    void readsFromTheOldestDayOfThePlan(Plan plan, LocalDate oldest) {
        profile(plan, "ACCOUNT_ADMIN");
        history.alerts("user", false, oldest, TODAY);
        verify(alerts).findVisibleBetween("user", false, Instant.parse(oldest + "T05:00:00Z"), TOMORROW);
        rejected(oldest.minusDays(1), TODAY, "HISTORY_OUTSIDE_PLAN");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACCOUNT_ADMIN", "VEHICLE_OWNER"})
    void adminAndOwnerReadTrips(String role) {
        profile(Plan.FLEET, role);
        history.trips("user", null, TODAY, TODAY);
        verify(trips).listBetween("user", null, Instant.parse("2026-12-20T05:00:00Z"), TOMORROW);
    }

    @Test
    void personalHasNoTrips() {
        profile(Plan.PERSONAL, "ACCOUNT_ADMIN");
        assertThatThrownBy(() -> history.trips("user", null, TODAY, TODAY)).hasMessage("PLAN_NOT_ALLOWED");
        verifyNoInteractions(trips);
    }

    @Test
    void rejectsTheDriverAndAUserWithoutAccount() {
        rejected(TODAY, TODAY, "NO_ACCOUNT");
        profile(Plan.BUSINESS, "DRIVER");
        rejected(TODAY, TODAY, "HISTORY_FORBIDDEN");
        verifyNoInteractions(trips, alerts);
    }

    @Test
    void rejectsInvalidDates() {
        profile(Plan.FLEET, "ACCOUNT_ADMIN");
        rejected(TODAY, null, "INVALID_HISTORY_RANGE");
        rejected(null, TODAY, "INVALID_HISTORY_RANGE");
        rejected(TODAY, TODAY.minusDays(1), "INVALID_HISTORY_RANGE");
        rejected(TODAY, TODAY.plusDays(1), "INVALID_HISTORY_RANGE");
    }

    private void rejected(LocalDate from, LocalDate to, String code) {
        assertThatThrownBy(() -> history.trips("user", null, from, to)).hasMessage(code);
        assertThatThrownBy(() -> history.alerts("user", false, from, to)).hasMessage(code);
    }

    private void profile(Plan plan, String role) {
        when(profiles.findBySubject("user")).thenReturn(Optional.of(new UserProfile(
                UUID.randomUUID(), UUID.randomUUID(), "User", role, plan, null, false)));
    }
}
