package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.TrackZonesUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fleetpulse.alerts.enabled", havingValue = "true", matchIfMissing = true)
class ZoneMonitorJob {
    private static final Logger log = LoggerFactory.getLogger(ZoneMonitorJob.class);
    private final TrackZonesUseCase zones;

    ZoneMonitorJob(TrackZonesUseCase zones) {
        this.zones = zones;
    }

    @Scheduled(fixedDelayString = "${fleetpulse.alerts.fixed-delay:5000}")
    void track() {
        try {
            zones.execute();
        } catch (RuntimeException e) {
            log.error("Zone monitor run failed", e);
        }
    }
}
