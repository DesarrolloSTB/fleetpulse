package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.NewUser;
import com.fleetpulse.coreapi.domain.user.UserIdentity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

/** The profiles of the users ({@code user_profile}) and their vehicles. */
public interface UserDirectoryPort {
    List<ManagedUser> list(UUID accountId);

    Optional<UserIdentity> find(UUID accountId, UUID userId);

    /** Locks the account-scoped profile and runs the mutation in the same database transaction. */
    <T> T withLockedUser(UUID accountId, UUID userId, Function<UserIdentity, T> mutation);

    ManagedUser update(UUID accountId, UUID userId, NewUser user);

    void delete(UUID accountId, UUID userId);

    boolean emailExists(String email);

    boolean vehiclesBelongTo(List<UUID> vehicleIds, UUID accountId);

    /** Saves the profile and assigns the vehicles to the user, in one transaction. */
    ManagedUser save(UUID accountId, String keycloakId, NewUser user);
}
