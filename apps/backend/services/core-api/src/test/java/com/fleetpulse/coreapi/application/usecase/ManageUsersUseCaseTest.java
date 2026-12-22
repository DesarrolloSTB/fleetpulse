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
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.TemporaryPassword;
import com.fleetpulse.coreapi.domain.user.UserIdentity;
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
    private final NewUser driver = new NewUser("Driver", "driver@example.org", ManagedRole.DRIVER,
            "+593991112222", true, true, List.of());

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

    @Test
    void createsSecondAccountAdminOnFleetAndBusinessWithoutPhone() {
        var secondAdmin = new NewUser("Second Admin", "admin2@example.org", ManagedRole.ACCOUNT_ADMIN,
                null, false, true, List.of());
        when(directory.vehiclesBelongTo(List.of(), account)).thenReturn(true);
        when(identity.createUser(eq(secondAdmin.name()), eq(secondAdmin.email()),
                eq(ManagedRole.ACCOUNT_ADMIN), anyString()))
                .thenReturn("kc-admin-2");
        var saved = new ManagedUser(UUID.randomUUID(), secondAdmin.name(), secondAdmin.email(),
                ManagedRole.ACCOUNT_ADMIN, null, false, false, true, List.of());
        when(directory.save(account, "kc-admin-2", secondAdmin)).thenReturn(saved);

        var created = users(Plan.FLEET).create("admin", secondAdmin);
        assertThat(created.user().role()).isEqualTo(ManagedRole.ACCOUNT_ADMIN);
        assertThat(created.user().isMainAdmin()).isFalse();
    }

    @Test
    void requiresPhoneForDriverOnCreateAndUpdate() {
        var driverWithoutPhone = new NewUser("Driver", "d@example.org", ManagedRole.DRIVER, null, false, true, List.of());
        assertThatThrownBy(() -> users(Plan.FLEET).create("admin", driverWithoutPhone))
                .hasMessage("PHONE_REQUIRED");

        UUID userId = UUID.randomUUID();
        var existing = new UserIdentity(new ManagedUser(userId, "Driver", "d@example.org",
                ManagedRole.DRIVER, null, false, false, true, List.of()), "kc-d");
        when(directory.withLockedUser(eq(account), eq(userId), any())).thenAnswer(inv -> {
            java.util.function.Function<UserIdentity, ManagedUser> fn = inv.getArgument(2);
            return fn.apply(existing);
        });
        assertThatThrownBy(() -> users(Plan.FLEET).update("admin", userId, driverWithoutPhone))
                .hasMessage("PHONE_REQUIRED");
        verifyNoInteractions(identity);
    }

    @Test
    void rejectsDriverWithTwoVehiclesButAllowsOwnerWithTwoVehicles() {
        UUID v1 = UUID.randomUUID();
        UUID v2 = UUID.randomUUID();
        var driverTwoVehicles = new NewUser("Driver", "d@example.org", ManagedRole.DRIVER,
                "+593991112222", false, true, List.of(v1, v2));
        assertThatThrownBy(() -> users(Plan.FLEET).create("admin", driverTwoVehicles))
                .hasMessage("ONE_VEHICLE_PER_DRIVER");

        var ownerTwoVehicles = new NewUser("Owner", "o@example.org", ManagedRole.VEHICLE_OWNER,
                null, false, true, List.of(v1, v2));
        when(directory.vehiclesBelongTo(List.of(v1, v2), account)).thenReturn(true);
        when(identity.createUser(eq("Owner"), eq("o@example.org"), eq(ManagedRole.VEHICLE_OWNER), anyString()))
                .thenReturn("kc-owner");
        when(directory.save(account, "kc-owner", ownerTwoVehicles)).thenReturn(new ManagedUser(
                UUID.randomUUID(), "Owner", "o@example.org", ManagedRole.VEHICLE_OWNER,
                null, false, false, true, List.of(v1, v2)));
        assertThat(users(Plan.BUSINESS).create("admin", ownerTwoVehicles).user().vehicleIds()).hasSize(2);
    }

    @Test
    void protectsMainAdminFromDeletionWhileAllowingSecondAdminDeletion() {
        UUID mainId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        var main = new UserIdentity(new ManagedUser(mainId, "Main", "main@example.org",
                ManagedRole.ACCOUNT_ADMIN, null, true, false, true, List.of()), "kc-main");
        var second = new UserIdentity(new ManagedUser(secondId, "Second", "second@example.org",
                ManagedRole.ACCOUNT_ADMIN, null, false, false, true, List.of()), "kc-second");
        when(directory.withLockedUser(eq(account), eq(mainId), any())).thenAnswer(inv -> {
            java.util.function.Function<UserIdentity, ManagedUser> fn = inv.getArgument(2);
            return fn.apply(main);
        });
        when(directory.withLockedUser(eq(account), eq(secondId), any())).thenAnswer(inv -> {
            java.util.function.Function<UserIdentity, ManagedUser> fn = inv.getArgument(2);
            return fn.apply(second);
        });

        assertThatThrownBy(() -> users(Plan.FLEET).delete("admin", mainId))
                .hasMessage("MAIN_ADMIN_PROTECTED");
        verify(directory, never()).delete(account, mainId);

        assertThat(users(Plan.FLEET).delete("admin", secondId).id()).isEqualTo(secondId);
        verify(directory).delete(account, secondId);
        verify(identity).deleteUser("kc-second");
    }

    @Test
    void onlyMainAdminCanUpdateOrResetMainAdmin() {
        UUID mainId = UUID.randomUUID();
        var main = new UserIdentity(new ManagedUser(mainId, "Main", "main@example.org",
                ManagedRole.ACCOUNT_ADMIN, null, true, false, true, List.of()), "kc-main");
        var change = new NewUser("Main", "attacker@example.org", ManagedRole.ACCOUNT_ADMIN,
                null, false, true, List.of());
        when(directory.withLockedUser(eq(account), eq(mainId), any())).thenAnswer(inv -> {
            java.util.function.Function<UserIdentity, Object> fn = inv.getArgument(2);
            return fn.apply(main);
        });
        when(directory.vehiclesBelongTo(List.of(), account)).thenReturn(true);

        assertThatThrownBy(() -> users(Plan.FLEET).update("kc-second", mainId, change))
                .hasMessage("MAIN_ADMIN_PROTECTED");
        assertThatThrownBy(() -> users(Plan.FLEET).resetPassword("kc-second", mainId))
                .hasMessage("MAIN_ADMIN_PROTECTED");
        verifyNoInteractions(identity);

        assertThat(users(Plan.FLEET).resetPassword("kc-main", mainId).temporaryPassword()).isNotBlank();
        verify(identity).resetPassword(eq("kc-main"), anyString());
    }

    private ManageUsersUseCase users(Plan plan) {
        return new ManageUsersUseCase(subject -> Optional.of(new Account(account, plan, AccountStatus.ACTIVE, 10, 0)),
                identity, directory, events::add);
    }
}
