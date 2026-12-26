package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.RouteWayPort;
import com.fleetpulse.coreapi.application.usecase.TripRejected.Reason;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageRouteWaysUseCaseTest {

    private final RouteWayPort ways = mock(RouteWayPort.class);
    private final TripAccess access = mock(TripAccess.class);
    private final ManageRouteWaysUseCase useCase = new ManageRouteWaysUseCase(access, ways);
    private final UUID account = UUID.randomUUID();
    private final UUID way = UUID.randomUUID();

    @BeforeEach
    void admin() {
        UserProfile profile = mock(UserProfile.class);
        when(profile.accountId()).thenReturn(account);
        when(access.requireAdminWrite("admin")).thenReturn(profile);
    }

    @Test
    void theNameIsSavedWithoutSpacesAtTheEnds() {
        when(ways.save(account, way, "By the coast")).thenReturn(true);
        assertThatCode(() -> useCase.save("admin", way, " By the coast ")).doesNotThrowAnyException();
    }

    @Test
    void aWayOfAnotherAccountIsNotFound() {
        assertThatThrownBy(() -> useCase.save("admin", way, "Mine")).isInstanceOfSatisfying(TripRejected.class,
                error -> assertThat(error.reason()).isEqualTo(Reason.ROUTE_NOT_FOUND));
        assertThatThrownBy(() -> useCase.delete("admin", way)).isInstanceOf(TripRejected.class);
    }
}
