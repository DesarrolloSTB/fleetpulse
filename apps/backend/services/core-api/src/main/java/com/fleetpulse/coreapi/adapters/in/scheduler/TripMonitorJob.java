package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.ExpectArrivalsUseCase;
import com.fleetpulse.coreapi.application.usecase.MeasureTripsUseCase;
import com.fleetpulse.coreapi.application.usecase.MonitorTripsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fleetpulse.trips.enabled", havingValue = "true", matchIfMissing = true)
class TripMonitorJob {
    private static final Logger log = LoggerFactory.getLogger(TripMonitorJob.class);
    private final MonitorTripsUseCase monitor;
    private final ExpectArrivalsUseCase expect;
    private final MeasureTripsUseCase measure;

    TripMonitorJob(MonitorTripsUseCase monitor, ExpectArrivalsUseCase expect, MeasureTripsUseCase measure) {
        this.monitor = monitor;
        this.expect = expect;
        this.measure = measure;
    }

    @Scheduled(fixedDelayString = "${fleetpulse.trips.fixed-delay:30000}")
    void monitor() {
        try {
            monitor.execute();
            expect.execute();
            measure.execute();
        } catch (RuntimeException e) {
            log.error("Trip monitor run failed", e);
        }
    }
}
