package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.IdentityProviderPort;
import com.fleetpulse.coreapi.application.port.out.SignupPort;
import com.fleetpulse.coreapi.domain.account.PendingAccountUser;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Deletes {@code PENDING_PAYMENT} accounts older than the configured retention period (FTW-184). */
public class PurgePendingAccountsUseCase {
    private final SignupPort signupPort;
    private final IdentityProviderPort identity;
    private final Clock clock;

    public PurgePendingAccountsUseCase(SignupPort signupPort, IdentityProviderPort identity, Clock clock) {
        this.signupPort = signupPort;
        this.identity = identity;
        this.clock = clock;
    }

    public int purgeOlderThan(Duration maxAge) {
        Instant cutoff = clock.instant().minus(maxAge);
        List<PendingAccountUser> expired = signupPort.findPendingOlderThan(cutoff);
        for (PendingAccountUser pending : expired) {
            identity.deleteUser(pending.keycloakId());
            signupPort.deleteAccount(pending.accountId());
        }
        return expired.size();
    }
}
