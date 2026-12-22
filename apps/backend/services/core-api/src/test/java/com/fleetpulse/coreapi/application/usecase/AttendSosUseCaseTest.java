package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.AlertPublisherPort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AttendSosUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-21T18:10:00Z");
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();
    private static final UUID ALERT = UUID.randomUUID();
    private static final UUID VEHICLE = UUID.randomUUID();

    private final AccountPort accounts = subject -> Optional.of(new Account(ACCOUNT, Plan.FLEET, AccountStatus.ACTIVE, 10, 10));
    private final SosRepositoryPort sosRepo = mock();
    private final AlertPublisherPort alertPublisher = mock();
    private final AttendSosUseCase useCase = new AttendSosUseCase(
            accounts, sosRepo, alertPublisher, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void adminAttendsOpenAlertWithTrimmedNote() {
        when(sosRepo.findAdminUserId("admin", ACCOUNT)).thenReturn(Optional.of(ADMIN));
        SosAlert open = new SosAlert(ALERT, ACCOUNT, VEHICLE, null, NOW, NOW, NOW, null, -0.2, -78.5, NOW, null, null);
        SosAlert closed = new SosAlert(ALERT, ACCOUNT, VEHICLE, null, NOW, NOW, NOW, NOW, -0.2, -78.5, NOW, "Called driver", ADMIN);
        when(sosRepo.findAlertInAccount(ACCOUNT, ALERT)).thenReturn(Optional.of(open));
        when(sosRepo.attendAlert(ACCOUNT, ALERT, ADMIN, "Called driver", NOW)).thenReturn(Optional.of(closed));

        doThrow(new IllegalStateException("Redis down")).when(alertPublisher).publishSos(closed);

        SosAlert result = useCase.attend("admin", ALERT, "  Called driver  ");
        assertThat(result.closedAt()).isEqualTo(NOW);
        assertThat(result.note()).isEqualTo("Called driver");
        assertThat(result.attendedBy()).isEqualTo(ADMIN);
        verify(alertPublisher).publishSos(closed);
    }

    @Test
    void rejectsNonAdminBlankNoteMissingAlertAndAlreadyAttended() {
        when(sosRepo.findAdminUserId("driver", ACCOUNT)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.attend("driver", ALERT, "Note"))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.SOS_NOT_ALLOWED));

        when(sosRepo.findAdminUserId("admin", ACCOUNT)).thenReturn(Optional.of(ADMIN));
        assertThatThrownBy(() -> useCase.attend("admin", ALERT, "   "))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.NOTE_REQUIRED));

        when(sosRepo.findAlertInAccount(ACCOUNT, ALERT)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> useCase.attend("admin", ALERT, "Ok"))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.ALERT_NOT_FOUND));

        SosAlert alreadyClosed = new SosAlert(ALERT, ACCOUNT, VEHICLE, null, NOW, NOW, NOW, NOW, -0.2, -78.5, NOW, "Done", ADMIN);
        when(sosRepo.findAlertInAccount(ACCOUNT, ALERT)).thenReturn(Optional.of(alreadyClosed));
        assertThatThrownBy(() -> useCase.attend("admin", ALERT, "Ok"))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.ALREADY_ATTENDED));
    }
}
