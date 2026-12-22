package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.AdvanceSubscriptionsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Daily moves expired GRACE and READ_ONLY accounts to the next status (FTW-77). */
@Component
class SubscriptionAdvanceJob {
    private static final Logger log = LoggerFactory.getLogger(SubscriptionAdvanceJob.class);

    private final AdvanceSubscriptionsUseCase advanceSubscriptions;

    SubscriptionAdvanceJob(AdvanceSubscriptionsUseCase advanceSubscriptions) {
        this.advanceSubscriptions = advanceSubscriptions;
    }

    @Scheduled(cron = "${fleetpulse.subscription.advance-cron:0 30 3 * * *}")
    void advanceSubscriptions() {
        int advanced = advanceSubscriptions.advanceDue();
        if (advanced > 0) {
            log.info("Advanced expired subscriptions count={}", advanced);
        }
    }
}
