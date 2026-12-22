package com.fleetpulse.coreapi.application.usecase;

import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.EMAIL_TAKEN;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.ENGINE_PERMISSION_NOT_ALLOWED;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.MAIN_ADMIN_PROTECTED;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.NO_ACCOUNT;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.ONE_VEHICLE_PER_DRIVER;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.PHONE_REQUIRED;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.PLAN_NOT_ALLOWED;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.ROLE_NOT_ALLOWED;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.UNKNOWN_VEHICLE;
import static com.fleetpulse.coreapi.application.usecase.UserManagementRejected.Reason.USER_NOT_FOUND;

import com.fleetpulse.coreapi.application.port.out.AccountPort;
import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.UserDirectoryPort;
import com.fleetpulse.coreapi.domain.account.Account;
import com.fleetpulse.coreapi.domain.audit.AuditEvent;
import com.fleetpulse.coreapi.domain.audit.AuditEvent.Action;
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.TemporaryPassword;
import com.fleetpulse.coreapi.domain.user.UserIdentity;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Drivers and vehicle owners of the account of the admin (FTW-117, US-04). The account comes from
 * the admin, never from the request.
 */
public class ManageUsersUseCase {
    private final Consumer<AuditEvent> audit;
    private final AccountPort accounts;
    private final IdentityProviderPort identity;
    private final UserDirectoryPort directory;

    public ManageUsersUseCase(AccountPort accounts, IdentityProviderPort identity,
            UserDirectoryPort directory,
            Consumer<AuditEvent> audit) {
        this.audit = audit;
        this.accounts = accounts;
        this.identity = identity;
        this.directory = directory;
    }

    /** The new user and the temporary password, which is shown only once. */
    public record CreatedUser(ManagedUser user, String temporaryPassword) {
    }

    public CreatedUser create(String adminSubject, NewUser user) {
        Account account = accountManagingUsers(adminSubject);
        validateUser(account.id(), user);
        if (directory.emailExists(user.email())) {
            throw new UserManagementRejected(EMAIL_TAKEN);
        }
        String password = TemporaryPassword.generate();
        String keycloakId = identity.createUser(user.name(), user.email(), user.role(), password);
        ManagedUser created;
        try {
            created = directory.save(account.id(), keycloakId, user);
        } catch (RuntimeException e) {
            try {
                identity.deleteUser(keycloakId);
            } catch (RuntimeException cleanupFailure) {
                e.addSuppressed(cleanupFailure);
            }
            throw e;
        }
        audit.accept(AuditEvent.of(account.id(), adminSubject, Action.USER_CREATED, created.id()));
        return new CreatedUser(created, password);
    }

    public List<ManagedUser> list(String adminSubject) {
        return directory.list(accountManagingUsers(adminSubject).id());
    }

    public ManagedUser get(String adminSubject, UUID userId) {
        return find(accountManagingUsers(adminSubject).id(), userId).user();
    }

    public ManagedUser update(String adminSubject, UUID userId, NewUser change) {
        UUID accountId = accountManagingUsers(adminSubject).id();
        ManagedUser updated = directory.withLockedUser(accountId, userId,
                entry -> update(adminSubject, accountId, entry, change));
        audit.accept(AuditEvent.of(accountId, adminSubject, Action.USER_UPDATED, userId));
        return updated;
    }

    private ManagedUser update(String adminSubject, UUID accountId, UserIdentity entry, NewUser change) {
        ManagedUser previous = entry.user();
        if (previous.isMainAdmin() && !entry.keycloakId().equals(adminSubject)) {
            throw new UserManagementRejected(MAIN_ADMIN_PROTECTED);
        }
        if (previous.role() != change.role()) {
            throw new UserManagementRejected(ROLE_NOT_ALLOWED);
        }
        validateUser(accountId, change);
        boolean identityChanged = !previous.name().equals(change.name()) || !previous.email().equals(change.email());
        if (!previous.email().equals(change.email()) && directory.emailExists(change.email())) {
            throw new UserManagementRejected(EMAIL_TAKEN);
        }
        ManagedUser updated = directory.update(accountId, previous.id(), change);
        if (identityChanged) {
            identity.updateUser(entry.keycloakId(), change.name(), change.email());
        }
        return updated;
    }

    public ManagedUser delete(String adminSubject, UUID userId) {
        UUID accountId = accountManagingUsers(adminSubject).id();
        return directory.withLockedUser(accountId, userId, entry -> {
            if (entry.user().isMainAdmin()) {
                throw new UserManagementRejected(MAIN_ADMIN_PROTECTED);
            }
            directory.delete(accountId, userId);
            identity.deleteUser(entry.keycloakId());
            audit.accept(AuditEvent.of(accountId, adminSubject, Action.USER_DELETED, userId));
            return entry.user();
        });
    }

    public CreatedUser resetPassword(String adminSubject, UUID userId) {
        UUID accountId = accountManagingUsers(adminSubject).id();
        return directory.withLockedUser(accountId, userId, entry -> {
            if (entry.user().isMainAdmin() && !entry.keycloakId().equals(adminSubject)) {
                throw new UserManagementRejected(MAIN_ADMIN_PROTECTED);
            }
            String password = TemporaryPassword.generate();
            identity.resetPassword(entry.keycloakId(), password);
            audit.accept(AuditEvent.of(accountId, adminSubject, Action.PASSWORD_RESET, userId));
            return new CreatedUser(entry.user(), password);
        });
    }

    private void validateUser(UUID accountId, NewUser user) {
        if (!user.hasValidEnginePermission()) {
            throw new UserManagementRejected(ENGINE_PERMISSION_NOT_ALLOWED);
        }
        if (!user.hasValidPhone()) {
            throw new UserManagementRejected(PHONE_REQUIRED);
        }
        if (!user.hasValidVehicleCount()) {
            throw new UserManagementRejected(ONE_VEHICLE_PER_DRIVER);
        }
        if (!directory.vehiclesBelongTo(user.vehicleIds(), accountId)) {
            throw new UserManagementRejected(UNKNOWN_VEHICLE);
        }
    }

    private UserIdentity find(UUID accountId, UUID userId) {
        return directory.find(accountId, userId)
                .orElseThrow(() -> new UserManagementRejected(USER_NOT_FOUND));
    }

    private Account accountManagingUsers(String adminSubject) {
        Account account = accounts.findBySubject(adminSubject)
                .orElseThrow(() -> new UserManagementRejected(NO_ACCOUNT));
        if (!account.plan().allowsUserManagement()) {
            throw new UserManagementRejected(PLAN_NOT_ALLOWED);
        }
        return account;
    }
}
