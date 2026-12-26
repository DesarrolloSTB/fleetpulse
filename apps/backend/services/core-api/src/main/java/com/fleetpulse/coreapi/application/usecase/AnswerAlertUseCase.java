package com.fleetpulse.coreapi.application.usecase;

import com.fleetpulse.coreapi.application.port.out.AlertPort;
import java.util.UUID;

/** "It was me": a person says why a GPS has no power (FTW-278). False when the user cannot answer that alert. */
public class AnswerAlertUseCase {
    private final AlertPort alerts;

    public AnswerAlertUseCase(AlertPort alerts) {
        this.alerts = alerts;
    }

    public boolean execute(String subject, UUID alertId, String reason) {
        return alerts.answer(subject, alertId, reason.strip());
    }
}
