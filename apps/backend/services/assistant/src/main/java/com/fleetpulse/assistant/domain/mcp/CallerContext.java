package com.fleetpulse.assistant.domain.mcp;

import java.util.UUID;

/** Server-resolved tenant, role, and subscription state derived from the JWT subject. */
public record CallerContext(
        UUID accountId,
        UUID profileId,
        CallerRole role,
        String plan,
        String accountStatus) {

    public boolean isBusinessPlan() {
        return "BUSINESS".equals(plan);
    }

    public boolean isOperational() {
        return "ACTIVE".equals(accountStatus) || "GRACE".equals(accountStatus);
    }
}
