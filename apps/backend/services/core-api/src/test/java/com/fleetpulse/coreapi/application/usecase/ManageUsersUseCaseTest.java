package com.fleetpulse.coreapi.application.usecase;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.UserDirectoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.user.ManagedRole;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.TemporaryPassword;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ManageUsersUseCaseTest {
    private final List<AuditEvent> events = new ArrayList<>();
    private final IdentityProviderPort identity = mock();
    private final UserDirectoryPort directory = mock();
    private final UUID account = UUID.randomUUID();
    private final NewUser driver = new NewUser("Driver", "driver@example.org", ManagedRole.DRIVER, true, List.of());

    @Test
    void removesNewIdentityIfSavingItsProfileFails() {
        when(directory.vehiclesBelongTo(driver.vehicleIds(), account)).thenReturn(true);
        when(identity.createUser(eq(driver.name()), eq(driver.email()), eq(driver.role()), anyString()))
                .thenReturn("subject");
        var failure = new IllegalStateException("Could not save profile");
        when(directory.save(account, "subject", driver)).thenThrow(failure);
        assertThatThrownBy(() -> users(Plan.FLEET).create("admin", driver)).isSameAs(failure);
        verify(identity).deleteUser("subject");
        assertThat(events).isEmpty();
    }

    @Test
    void rejectsOwnerEnginePermissionAndTakenEmailsBeforeCreatingAnIdentity() {
        var owner = new NewUser("Owner", driver.email(), ManagedRole.VEHICLE_OWNER, true, List.of());
        assertThatThrownBy(() -> users(Plan.BUSINESS).create("admin", owner))
                .hasMessage("ENGINE_PERMISSION_NOT_ALLOWED");
        when(directory.vehiclesBelongTo(driver.vehicleIds(), account)).thenReturn(true);
        when(directory.emailExists(driver.email())).thenReturn(true);
        assertThatThrownBy(() -> users(Plan.FLEET).create("admin", driver)).hasMessage("EMAIL_TAKEN");
        verifyNoInteractions(identity);
    }

    @Test
    void personalPlanCannotManageUsers() {
        assertThatThrownBy(() -> users(Plan.PERSONAL).list("admin")).hasMessage("PLAN_NOT_ALLOWED");
        verifyNoInteractions(identity, directory);
    }

    @Test
    void generatesPasswordsThatMeetTheRealmPolicy() {
        assertThat(TemporaryPassword.generate()).matches("(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])[A-Za-z0-9]{12}");
    }

    private ManageUsersUseCase users(Plan plan) {
        return new ManageUsersUseCase(subject -> Optional.of(new Account(account, plan, AccountStatus.ACTIVE)),
                identity, directory, events::add);
    }
}
