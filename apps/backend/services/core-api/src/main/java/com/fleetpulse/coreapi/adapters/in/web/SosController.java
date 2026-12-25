package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.SosApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Alert;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SosAttendInput;
import com.fleetpulse.coreapi.adapters.in.web.api.model.SosInput;
import com.fleetpulse.coreapi.application.usecase.AttendSosUseCase;
import com.fleetpulse.coreapi.application.usecase.SendSosUseCase;
import com.fleetpulse.coreapi.application.usecase.SosRejectedException;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/** SOS of a vehicle: send and attend. */
@RestController
class SosController implements SosApi {

    private static final Logger log = LoggerFactory.getLogger(SosController.class);

    private final SendSosUseCase sendSos;
    private final AttendSosUseCase attendSos;

    SosController(SendSosUseCase sendSos, AttendSosUseCase attendSos) {
        this.sendSos = sendSos;
        this.attendSos = attendSos;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Alert> sendSos(UUID vehicleId, SosInput sosInput) {
        String subject = CurrentUser.subject();
        var result = sendSos.send(subject, vehicleId, SosMapper.toCommand(sosInput));
        log.info("SOS {} user={} vehicle={} alert={}",
                result.created() ? "opened" : "replayed", subject, vehicleId, result.alert().id());
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(SosMapper.toAlert(result.alert()));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Alert> attendSos(UUID alertId, SosAttendInput sosAttendInput) {
        String subject = CurrentUser.subject();
        var attended = attendSos.attend(subject, alertId, sosAttendInput.getNote());
        log.info("SOS attended admin={} alert={}", subject, alertId);
        return ResponseEntity.ok(SosMapper.toAlert(attended));
    }

    @ExceptionHandler(SosRejectedException.class)
    ResponseEntity<ErrorResponse> sosRejected(SosRejectedException rejection) {
        return SosMapper.toErrorResponse(rejection);
    }
}
