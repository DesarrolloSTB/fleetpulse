package com.fleetpulse.coreapi.domain.user;

/** An account profile and the identity used for its Keycloak login. */
public record UserIdentity(ManagedUser user, String keycloakId) {}
