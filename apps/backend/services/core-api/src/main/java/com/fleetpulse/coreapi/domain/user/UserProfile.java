package com.fleetpulse.coreapi.domain.user;

import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Plan;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Authenticated user profile joined with their account plan and status (FTW-180). */
public record UserProfile(
        UUID userId,
        UUID accountId,
        String name,
        String role,
        Plan plan,
        AccountStatus accountStatus,
        Permissions permissions,
        @Nullable String accountName) {
    public UserProfile(UUID userId, UUID accountId, String name, String role, Plan plan,
                       AccountStatus accountStatus, boolean canShareLinks) {
        this(userId, accountId, name, role, plan, accountStatus,
                new Permissions(canShareLinks, canShareLinks, false, false), null);
    }
}
