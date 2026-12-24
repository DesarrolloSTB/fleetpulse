package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.PurgePendingAccountsUseCase;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically deletes unpaid PENDING_PAYMENT accounts older than 7 days (FTW-184). */
@Component
public class PendingAccountCleanupJob {
    private static final Logger log = LoggerFactory.getLogger(PendingAccountCleanupJob.class);
    public static final Duration RETENTION = Duration.ofDays(7);

    private final PurgePendingAccountsUseCase purgePendingAccounts;

    PendingAccountCleanupJob(PurgePendingAccountsUseCase purgePendingAccounts) {
        this.purgePendingAccounts = purgePendingAccounts;
    }

    @Scheduled(cron = "${fleetpulse.signup.cleanup-cron:0 0 3 * * *}")
    void purgeExpiredPendingAccounts() {
        int purged = purgePendingAccounts.purgeOlderThan(RETENTION);
        if (purged > 0) {
            log.info("Purged expired pending-payment accounts count={}", purged);
        }
    }
}
