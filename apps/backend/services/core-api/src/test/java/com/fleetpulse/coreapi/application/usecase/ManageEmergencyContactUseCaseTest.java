package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.EmergencyContactPort;
import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.sos.EmergencyContact;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageEmergencyContactUseCaseTest {
    private static final UUID ACCOUNT = UUID.randomUUID();
    private static final UUID ADMIN = UUID.randomUUID();

    private final SosRepositoryPort sosRepo = mock();
    private final EmergencyContactPort contacts = mock();

    @Test
    void personalAdminCanSetAndGetEmergencyContact() {
        var useCase = useCase(Plan.PERSONAL);
        when(sosRepo.findAdminUserId("admin", ACCOUNT)).thenReturn(Optional.of(ADMIN));
        var contact = new EmergencyContact("  Ana Perez ", " +593991112222 ", " ana@example.org ");
        var trimmed = new EmergencyContact("Ana Perez", "+593991112222", "ana@example.org");
        when(contacts.save(ACCOUNT, trimmed)).thenReturn(trimmed);
        when(contacts.findByAccountId(ACCOUNT)).thenReturn(Optional.of(trimmed));

        assertThat(useCase.set("admin", contact)).isEqualTo(trimmed);
        assertThat(useCase.get("admin")).isEqualTo(trimmed);
    }

    @Test
    void rejectsFleetAdminAndMissingContact() {
        var fleet = useCase(Plan.FLEET);
        when(sosRepo.findAdminUserId("admin", ACCOUNT)).thenReturn(Optional.of(ADMIN));
        assertThatThrownBy(() -> fleet.get("admin"))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.CONTACT_NOT_ALLOWED));

        var personal = useCase(Plan.PERSONAL);
        when(contacts.findByAccountId(ACCOUNT)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> personal.get("admin"))
                .isInstanceOfSatisfying(SosRejectedException.class,
                        r -> assertThat(r.reason()).isEqualTo(SosRejectedException.Reason.CONTACT_NOT_FOUND));
    }

    private ManageEmergencyContactUseCase useCase(Plan plan) {
        AccountPort accounts = subject -> Optional.of(new Account(ACCOUNT, plan, AccountStatus.ACTIVE, 1, 1));
        return new ManageEmergencyContactUseCase(accounts, sosRepo, contacts);
    }
}
