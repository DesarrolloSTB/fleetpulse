package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.port.out.OutboxPort;
import java.time.Duration;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class OutboxPublishJob {
    private static final Logger log = LoggerFactory.getLogger(OutboxPublishJob.class);
    private static final int MAX_PER_RUN = 10;
    private final OutboxPort outbox;

    OutboxPublishJob(OutboxPort outbox) {
        this.outbox = outbox;
    }

    @Scheduled(fixedDelay = 5000)
    void publish() {
        try {
            // It stops at the first failure: n8n is probably down.
            for (int sent = 0; sent < MAX_PER_RUN && outbox.publishNext(); sent++) { }
        } catch (RuntimeException failure) {
            log.error("Outbox publisher run failed", failure);
        }
    }

    @Scheduled(cron = "${fleetpulse.outbox.cleanup-cron:0 0 3 * * *}")
    void cleanup() {
        int deleted = outbox.deleteSentBefore(Instant.now().minus(Duration.ofDays(30)));
        if (deleted > 0) log.info("Deleted sent outbox events count={}", deleted);
    }
}
