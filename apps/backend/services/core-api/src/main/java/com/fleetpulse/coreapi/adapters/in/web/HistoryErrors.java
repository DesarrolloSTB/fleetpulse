package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.application.usecase.GetVehicleHistoryUseCase.HistoryRejected;
import java.time.LocalDate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/** Errors of the range of dates in the vehicle history, trips and alerts. */
@RestControllerAdvice(assignableTypes = {VehiclesController.class, TripsController.class, AlertsController.class})
class HistoryErrors {

    @ExceptionHandler
    ResponseEntity<ErrorResponse> rejected(HistoryRejected error) {
        return switch (error.reason) {
            case INVALID_HISTORY_RANGE -> error(HttpStatus.BAD_REQUEST, error, "Invalid history range");
            case HISTORY_RANGE_TOO_LARGE -> error(HttpStatus.BAD_REQUEST, error, "Split the interval");
            case VEHICLE_NOT_FOUND -> error(HttpStatus.NOT_FOUND, error, "Vehicle not found");
            case HISTORY_OUTSIDE_PLAN -> error(HttpStatus.FORBIDDEN, error, "Your plan does not include these dates");
            case NO_ACCOUNT, HISTORY_FORBIDDEN -> error(HttpStatus.FORBIDDEN, error, "You cannot read this history");
        };
    }

    /** VehiclesController answers its own dates first. */
    @ExceptionHandler
    ResponseEntity<ErrorResponse> malformedDay(MethodArgumentTypeMismatchException error) {
        if (error.getRequiredType() != LocalDate.class) throw error;
        return ResponseEntity.badRequest().body(new ErrorResponse("INVALID_HISTORY_RANGE", "Invalid history range"));
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, HistoryRejected error, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(error.reason.name(), message));
    }
}
