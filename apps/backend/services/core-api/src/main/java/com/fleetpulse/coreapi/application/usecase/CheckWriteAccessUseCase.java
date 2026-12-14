package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AccountPort;

/**
 * May this user change data? Not when the account is read-only or canceled (FTW-116, US-18 #4).
 * A user without a profile has no account to protect; the endpoint itself rejects them.
 */
public class CheckWriteAccessUseCase {
    private final AccountPort accounts;

    public CheckWriteAccessUseCase(AccountPort accounts) {
        this.accounts = accounts;
    }

    public boolean canWrite(String subject) {
        return accounts.findBySubject(subject)
                .map(account -> account.status().allowsWrites())
                .orElse(true);
    }
}
