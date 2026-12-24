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
    private static final System.Logger LOG = System.getLogger(PurgePendingAccountsUseCase.class.getName());

    private final SignupPort signupPort;
    private final IdentityProviderPort identity;
    private final StartCheckoutUseCase startCheckout;
    private final Clock clock;

    public PurgePendingAccountsUseCase(SignupPort signupPort, IdentityProviderPort identity,
                                       StartCheckoutUseCase startCheckout, Clock clock) {
        this.signupPort = signupPort;
        this.identity = identity;
        this.startCheckout = startCheckout;
        this.clock = clock;
    }

    public int purgeOlderThan(Duration maxAge) {
        Instant cutoff = clock.instant().minus(maxAge);
        List<PendingAccountUser> expired = signupPort.findPendingOlderThan(cutoff);
        int purged = 0;
        for (PendingAccountUser pending : expired) {
            try {
                startCheckout.expireOpen(pending.accountId());
                if (signupPort.purgePendingAccount(pending.accountId(),
                        () -> identity.deleteUser(pending.keycloakId()))) {
                    purged++;
                }
            } catch (RuntimeException failure) {
                LOG.log(System.Logger.Level.WARNING,
                        "Failed to purge pending account=" + pending.accountId(), failure);
            }
        }
        return purged;
    }
}
