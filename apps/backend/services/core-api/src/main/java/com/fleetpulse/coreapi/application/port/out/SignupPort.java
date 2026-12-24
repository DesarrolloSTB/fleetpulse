package com.fleetpulse.coreapi.application.port.out;

import com.fleetpulse.coreapi.domain.account.PendingAccountUser;
import com.fleetpulse.coreapi.domain.account.SignupCommand;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Persistence operations for self-service sign-up and pending account cleanup (FTW-184). */
public interface SignupPort {
    boolean emailExists(String email);

    UUID createPendingAccount(SignupCommand command, String keycloakUserId);

    List<PendingAccountUser> findPendingOlderThan(Instant cutoff);

    boolean purgePendingAccount(UUID accountId, Runnable beforeCommit);

    void deleteAccount(UUID accountId);
}
