package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import com.fleetpulse.coreapi.application.port.out.LiveStatePort;
import com.fleetpulse.coreapi.domain.alert.AlertPolicy;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Opens and closes the alerts of every vehicle (FTW-197). A vehicle that fails does not stop the others. */
public class MonitorAlertsUseCase {
    private static final Logger log = LoggerFactory.getLogger(MonitorAlertsUseCase.class);

    private final AlertPort alerts;
    private final LiveStatePort liveStates;
    private final AlertPolicy policy;

    public MonitorAlertsUseCase(AlertPort alerts, LiveStatePort liveStates, AlertPolicy policy) {
        this.alerts = alerts;
        this.liveStates = liveStates;
        this.policy = policy;
    }

    public void execute() {
        Instant now = Instant.now();
        for (var vehicle : alerts.findMonitored()) {
            try {
                var live = liveStates.findLiveState(vehicle.id(), now).orElse(null);
                var decision = policy.evaluate(vehicle.watch(), vehicle.armed(), vehicle.speedLimit(), live,
                        vehicle.openTypes(), now);
                alerts.apply(vehicle, decision);
            } catch (RuntimeException e) {
                log.warn("Alert check failed vehicle={}", vehicle.id(), e);
            }
        }
    }
}
