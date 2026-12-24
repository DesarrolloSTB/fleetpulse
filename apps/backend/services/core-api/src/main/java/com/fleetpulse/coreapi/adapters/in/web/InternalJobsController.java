package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.scheduler.PendingAccountCleanupJob;
import com.fleetpulse.coreapi.adapters.in.web.api.InternalApi;
import com.fleetpulse.coreapi.application.usecase.PurgePendingAccountsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

/** Internal endpoints invoked by the scheduler service account (FTW-215). */
@RestController
class InternalJobsController implements InternalApi {

    private static final Logger log = LoggerFactory.getLogger(InternalJobsController.class);

    private final PurgePendingAccountsUseCase purgePendingAccounts;

    InternalJobsController(PurgePendingAccountsUseCase purgePendingAccounts) {
        this.purgePendingAccounts = purgePendingAccounts;
    }

    @Override
    @PreAuthorize("hasRole('SCHEDULER')")
    public ResponseEntity<Void> runPendingAccountCleanup() {
        int purged = purgePendingAccounts.purgeOlderThan(PendingAccountCleanupJob.RETENTION);
        if (purged > 0) {
            log.info("Purged expired pending-payment accounts via internal endpoint count={}", purged);
        }
        return ResponseEntity.noContent().build();
    }
}
