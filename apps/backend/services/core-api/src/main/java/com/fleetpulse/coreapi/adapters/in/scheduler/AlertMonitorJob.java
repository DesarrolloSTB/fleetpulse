package com.fleetpulse.coreapi.adapters.in.scheduler;

import com.fleetpulse.coreapi.application.usecase.MonitorAlertsUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "fleetpulse.alerts.enabled", havingValue = "true", matchIfMissing = true)
class AlertMonitorJob {
    private static final Logger log = LoggerFactory.getLogger(AlertMonitorJob.class);
    private final MonitorAlertsUseCase monitor;

    AlertMonitorJob(MonitorAlertsUseCase monitor) {
        this.monitor = monitor;
    }

    @Scheduled(fixedDelayString = "${fleetpulse.alerts.fixed-delay:5000}")
    void monitor() {
        try {
            monitor.execute();
        } catch (RuntimeException e) {
            log.error("Alert monitor run failed", e);
        }
    }
}
