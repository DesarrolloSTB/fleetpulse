package com.fleetpulse.gpsgateway.adapters.in.web;

import com.fleetpulse.gpsgateway.application.usecase.TrackerUnauthorizedException;
import com.fleetpulse.gpsgateway.domain.position.InvalidPositionException;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** The same error answers for the positions, the stop time and the SOS of a phone. */
@RestControllerAdvice(assignableTypes = {TrackerController.class, TrackerSosController.class})
class TrackerErrors {

    @ExceptionHandler(InvalidPositionException.class)
    ResponseEntity<Map<String, String>> invalidPosition(InvalidPositionException error) {
        return invalid(error.getMessage());
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> unreadableBody() {
        return invalid("Invalid JSON body");
    }

    @ExceptionHandler(TrackerUnauthorizedException.class)
    ResponseEntity<Map<String, String>> unauthorized(TrackerUnauthorizedException error) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("code", "INVALID_TRACKER_TOKEN", "message", error.getMessage()));
    }

    private static ResponseEntity<Map<String, String>> invalid(String message) {
        return ResponseEntity.badRequest().body(Map.of("code", "INVALID_POSITION", "message", message));
    }
}
