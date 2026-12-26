package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.AlertsApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Alert;
import com.fleetpulse.coreapi.adapters.in.web.api.model.AlertAnswerInput;
import com.fleetpulse.coreapi.application.usecase.AnswerAlertUseCase;
import com.fleetpulse.coreapi.application.usecase.ListAlertsUseCase;
import com.fleetpulse.coreapi.application.usecase.ListHistoryUseCase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AlertsController implements AlertsApi {
    private final ListAlertsUseCase listAlerts;
    private final ListHistoryUseCase history;
    private final AnswerAlertUseCase answerAlert;

    AlertsController(ListAlertsUseCase listAlerts, ListHistoryUseCase history, AnswerAlertUseCase answerAlert) {
        this.listAlerts = listAlerts;
        this.history = history;
        this.answerAlert = answerAlert;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<List<Alert>> listAlerts(Boolean active, LocalDate from, LocalDate to) {
        boolean onlyActive = Boolean.TRUE.equals(active);
        if (from != null || to != null) {
            return ResponseEntity.ok(history.alerts(CurrentUser.subject(), onlyActive, from, to).stream()
                    .map(AlertsController::toResponse).toList());
        }
        var alerts = listAlerts.list(CurrentUser.subject(), onlyActive)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Your user has no account"));
        return ResponseEntity.ok(alerts.stream().map(AlertsController::toResponse).toList());
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Void> answerAlert(UUID alertId, AlertAnswerInput input) {
        if (!answerAlert.execute(CurrentUser.subject(), alertId, input.getReason())) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Alert not found, or it has an answer");
        }
        return ResponseEntity.noContent().build();
    }

    private static Alert toResponse(com.fleetpulse.coreapi.domain.alert.Alert alert) {
        return new Alert(alert.id(), alert.vehicleId(), Alert.TypeEnum.valueOf(alert.type().name()),
                alert.startedAt().atOffset(ZoneOffset.UTC))
                .value(alert.value())
                .closedAt(alert.closedAt() == null ? null : alert.closedAt().atOffset(ZoneOffset.UTC))
                .lat(alert.lat() == null ? null : BigDecimal.valueOf(alert.lat()))
                .lon(alert.lon() == null ? null : BigDecimal.valueOf(alert.lon()))
                .positionAt(alert.positionAt() == null ? null : alert.positionAt().atOffset(ZoneOffset.UTC))
                .answeredBy(alert.answeredBy())
                .answer(alert.answer());
    }
}
