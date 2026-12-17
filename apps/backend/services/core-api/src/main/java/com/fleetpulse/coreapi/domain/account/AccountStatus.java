package com.fleetpulse.coreapi.domain.account;

/**
 * Account statuses of {@code account.status} (FTW-116, US-18 #4). After the 7 days of grace the
 * account is read-only until the admin pays: reads, alerts and SOS keep working, other writes do
 * not.
 */
public enum AccountStatus {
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
