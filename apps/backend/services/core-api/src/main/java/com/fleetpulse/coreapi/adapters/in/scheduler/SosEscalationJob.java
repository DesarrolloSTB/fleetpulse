package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.port.out.SosRepositoryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Escalates open SOS alerts that nobody attended in five minutes (FTW-74). */
@Component
class SosEscalationJob {
    private static final Logger log = LoggerFactory.getLogger(SosEscalationJob.class);
    private static final int BATCH_SIZE = 50;

    private final SosRepositoryPort sosRepo;

    SosEscalationJob(SosRepositoryPort sosRepo) {
        this.sosRepo = sosRepo;
    }

    @Scheduled(
            initialDelayString = "${fleetpulse.sos.escalation-delay-ms:30000}",
            fixedDelayString = "${fleetpulse.sos.escalation-delay-ms:30000}")
    void escalateUnattended() {
        int escalated = sosRepo.escalateUnattended(BATCH_SIZE);
        if (escalated > 0) {
            log.info("Escalated unattended SOS alerts count={}", escalated);
        }
    }
}
