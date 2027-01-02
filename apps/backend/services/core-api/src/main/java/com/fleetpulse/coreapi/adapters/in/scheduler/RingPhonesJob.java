package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.RingPhonesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Not in the request of the driver: an SOS never waits for Google (FTW-120). */
@Component
class RingPhonesJob {
    private static final Logger log = LoggerFactory.getLogger(RingPhonesJob.class);
    private static final int BATCH_SIZE = 50;

    private final RingPhonesUseCase ringPhones;

    RingPhonesJob(RingPhonesUseCase ringPhones) {
        this.ringPhones = ringPhones;
    }

    @Scheduled(
            initialDelayString = "${fleetpulse.sos.ring-delay-ms:2000}",
            fixedDelayString = "${fleetpulse.sos.ring-delay-ms:2000}")
    void ringPhones() {
        int done = ringPhones.execute(BATCH_SIZE);
        if (done > 0) {
            log.info("Sent alerts to the phones count={}", done);
        }
    }
}
