package com.fleetpulse.coreapi.domain.account;

import java.util.UUID;

/** A pending-payment account and its admin's Keycloak user id, used for 7-day cleanup (FTW-184). */
public record PendingAccountUser(UUID accountId, String keycloakId) {
}
