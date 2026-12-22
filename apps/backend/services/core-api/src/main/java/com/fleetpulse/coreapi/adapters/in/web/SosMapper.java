package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.model.Alert;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SosInput;
import com.fleetpulse.coreapi.application.usecase.SosRejectedException;
import com.fleetpulse.coreapi.domain.sos.SendSosCommand;
import com.fleetpulse.coreapi.domain.sos.SosAlert;
import java.math.BigDecimal;
import java.time.ZoneOffset;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Maps SOS domain models and rejections to the generated contract models and HTTP status codes. */
final class SosMapper {

    private SosMapper() {
    }

    static SendSosCommand toCommand(@Nullable SosInput input) {
        if (input == null) {
            return new SendSosCommand(null, null, null, null);
        }
        return new SendSosCommand(
                input.getClientId(),
                input.getLat() == null ? null : input.getLat().doubleValue(),
                input.getLon() == null ? null : input.getLon().doubleValue(),
                input.getSentAt() == null ? null : input.getSentAt().toInstant());
    }

    static Alert toAlert(SosAlert alert) {
        return new Alert()
                .id(alert.id())
                .vehicleId(alert.vehicleId())
                .type(Alert.TypeEnum.SOS)
                .startedAt(alert.startedAt().atOffset(ZoneOffset.UTC))
                .sentAt(alert.sentAt().atOffset(ZoneOffset.UTC))
                .receivedAt(alert.receivedAt().atOffset(ZoneOffset.UTC))
                .closedAt(alert.closedAt() == null ? null : alert.closedAt().atOffset(ZoneOffset.UTC))
                .lat(alert.lat() == null ? null : BigDecimal.valueOf(alert.lat()))
                .lon(alert.lon() == null ? null : BigDecimal.valueOf(alert.lon()))
                .positionAt(alert.positionAt() == null ? null : alert.positionAt().atOffset(ZoneOffset.UTC))
                .note(alert.note())
                .attendedBy(alert.attendedBy());
    }

    static ResponseEntity<ErrorResponse> toErrorResponse(SosRejectedException rejection) {
        String code = rejection.reason().name();
        return switch (rejection.reason()) {
            case VEHICLE_NOT_FOUND, ALERT_NOT_FOUND, CONTACT_NOT_FOUND ->
                ResponseEntity.status(HttpStatus.NOT_FOUND).body(new ErrorResponse(code, "Resource not found"));
            case SOS_NOT_ALLOWED, CONTACT_NOT_ALLOWED ->
                ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(code, "Action not allowed"));
            case INVALID_POSITION, NOTE_REQUIRED ->
                ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ErrorResponse(code, "Invalid SOS request"));
            case ALREADY_ATTENDED ->
                ResponseEntity.status(HttpStatus.CONFLICT).body(new ErrorResponse(code, "SOS already attended"));
        };
    }
}
