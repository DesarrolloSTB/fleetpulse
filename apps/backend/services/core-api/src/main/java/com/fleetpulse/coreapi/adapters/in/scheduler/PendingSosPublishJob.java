package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.SendSosUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Periodically retries Redis publishing for open APP SOS alerts that were saved while Redis was down (FTW-186). */
@Component
class PendingSosPublishJob {
    private static final Logger log = LoggerFactory.getLogger(PendingSosPublishJob.class);
    private static final int BATCH_SIZE = 50;

    private final SendSosUseCase sendSos;

    PendingSosPublishJob(SendSosUseCase sendSos) {
        this.sendSos = sendSos;
    }

    @Scheduled(
            initialDelayString = "${fleetpulse.sos.publish-retry-ms:5000}",
            fixedDelayString = "${fleetpulse.sos.publish-retry-ms:5000}")
    void publishPendingSos() {
        int published = sendSos.publishPendingAlerts(BATCH_SIZE);
        if (published > 0) {
            log.info("Published pending SOS alerts count={}", published);
        }
    }
}
