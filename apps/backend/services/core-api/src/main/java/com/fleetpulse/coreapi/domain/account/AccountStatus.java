package com.fleetpulse.coreapi.domain.account;

/**
 * Account statuses of {@code account.status} (FTW-116, FTW-184, US-18 #4). After signup the
 * account is {@code PENDING_PAYMENT} (read-only) until payment activates it. After 7 days of
 * grace the account is read-only until the admin pays.
 */
public enum AccountStatus {
    PENDING_PAYMENT(false),
    ACTIVE(true),
    GRACE(true),
    READ_ONLY(false),
    CANCELED(false);

    private final boolean allowsWrites;

    AccountStatus(boolean allowsWrites) {
        this.allowsWrites = allowsWrites;
    }

    public boolean allowsWrites() {
        return allowsWrites;
    }
}
