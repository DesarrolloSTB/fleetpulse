package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.AlertsApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Alert;
import com.fleetpulse.coreapi.application.usecase.ListAlertsUseCase;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class AlertsController implements AlertsApi {
    private final ListAlertsUseCase listAlerts;

    AlertsController(ListAlertsUseCase listAlerts) {
        this.listAlerts = listAlerts;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<List<Alert>> listAlerts(Boolean active) {
        var alerts = listAlerts.list(CurrentUser.subject(), Boolean.TRUE.equals(active))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Your user has no account"));
        return ResponseEntity.ok(alerts.stream().map(AlertsController::toResponse).toList());
    }

    private static Alert toResponse(com.fleetpulse.coreapi.domain.alert.Alert alert) {
        return new Alert(alert.id(), alert.vehicleId(), Alert.TypeEnum.valueOf(alert.type().name()),
                alert.startedAt().atOffset(ZoneOffset.UTC))
                .value(alert.value())
                .closedAt(alert.closedAt() == null ? null : alert.closedAt().atOffset(ZoneOffset.UTC))
                .lat(alert.lat() == null ? null : BigDecimal.valueOf(alert.lat()))
                .lon(alert.lon() == null ? null : BigDecimal.valueOf(alert.lon()))
                .positionAt(alert.positionAt() == null ? null : alert.positionAt().atOffset(ZoneOffset.UTC));
    }
}
