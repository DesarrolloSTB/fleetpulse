package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.PaymentGateway;
import com.fleetpulse.coreapi.application.port.out.SubscriptionPort;
import com.fleetpulse.coreapi.domain.account.AccountStatus;
import com.fleetpulse.coreapi.domain.account.Subscription;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/** Daily transition of accounts through GRACE, READ_ONLY and CANCELED (FTW-77). */
public class AdvanceSubscriptionsUseCase {
    private final SubscriptionPort subscriptions;
    private final PaymentGateway gateway;
    private final Clock clock;

    public AdvanceSubscriptionsUseCase(SubscriptionPort subscriptions, PaymentGateway gateway, Clock clock) {
        this.subscriptions = subscriptions;
        this.gateway = gateway;
        this.clock = clock;
    }

    public int advanceDue() {
        Instant now = clock.instant();
        List<Subscription> due = subscriptions.findDueForAdvance(now);
        int advanced = 0;
        PaymentGatewayException stripeFailure = null;
        for (Subscription subscription : due) {
            try {
                // The row is locked and re-read inside the transaction: a payment event that arrived
                // after the due list was read is not overwritten (FTW-77 review 5). The Stripe
                // subscription is canceled before the account becomes CANCELED, so nobody pays for
                // a canceled account (review 7); a failure rolls that account back and the job
                // retries it tomorrow without stopping the rest.
                if (subscriptions.applyLockedChange(subscription.accountId(), current -> {
                    Subscription next = current.advance(now);
                    if (next.status() == AccountStatus.CANCELED && current.stripeSubscriptionId() != null) {
                        gateway.cancelAtPeriodEnd(current.stripeSubscriptionId());
                    }
                    return next;
                })) {
                    advanced++;
                }
            } catch (PaymentGatewayException failure) {
                if (stripeFailure == null) {
                    stripeFailure = failure;
                } else {
                    stripeFailure.addSuppressed(failure);
                }
            }
        }
        if (stripeFailure != null) {
            throw stripeFailure;
        }
        return advanced;
    }
}