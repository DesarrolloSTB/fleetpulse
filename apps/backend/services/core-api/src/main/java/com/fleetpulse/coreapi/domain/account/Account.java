package com.fleetpulse.coreapi.domain.account;

import java.util.UUID;

/** The account of a user, with the plan and status that decide what it may do (FTW-116). */
public record Account(UUID id, Plan plan, AccountStatus status) {
}
