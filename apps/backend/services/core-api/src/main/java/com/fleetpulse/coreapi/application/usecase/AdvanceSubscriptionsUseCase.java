package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Daily transition of accounts through GRACE, READ_ONLY and CANCELED (FTW-77). */
public class AdvanceSubscriptionsUseCase {
    private final SubscriptionPort subscriptions;
    private final Clock clock;

    public AdvanceSubscriptionsUseCase(SubscriptionPort subscriptions, Clock clock) {
        this.subscriptions = subscriptions;
        this.clock = clock;
    }

    public int advanceDue() {
        Instant now = clock.instant();
        List<Subscription> due = subscriptions.findDueForAdvance(now);
        int advanced = 0;
        for (Subscription subscription : due) {
            // The row is locked and re-read inside the transaction: a payment event that arrived
            // after the due list was read is not overwritten (FTW-77 review 5).
            if (subscriptions.applyLockedChange(subscription.accountId(), current -> current.advance(now))) {
                advanced++;
            }
        }
        return advanced;
    }
}