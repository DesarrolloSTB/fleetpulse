package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.user.ManagedRole;

/** The login accounts of the users (Keycloak). Ids are the Keycloak user ids ({@code sub}). */
public interface IdentityProviderPort {
    /** Creates an enabled user with the role and a temporary password; returns their id. */
    String createUser(String name, String email, ManagedRole role, String temporaryPassword);

    /** Creates an enabled ACCOUNT_ADMIN user with a permanent password chosen at sign-up. */
    String createAdminUser(String name, String email, String password);

    void updateUser(String userId, String name, String email);

    void resetPassword(String userId, String temporaryPassword);

    void deleteUser(String userId);
}
