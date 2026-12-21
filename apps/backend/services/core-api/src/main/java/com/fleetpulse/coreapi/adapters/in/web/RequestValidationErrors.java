package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.application.usecase.MainAdminRequiredException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** A missing, too long or unreadable field in any request body: {@code 400 VALIDATION_ERROR}. */
@RestControllerAdvice
class RequestValidationErrors {

    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ErrorResponse> invalid() {
        return ResponseEntity.badRequest().body(new ErrorResponse("VALIDATION_ERROR", "Check the request fields"));
    }

    @ExceptionHandler(MainAdminRequiredException.class)
    ResponseEntity<ErrorResponse> mainAdminRequired() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(new ErrorResponse(
                "MAIN_ADMIN_REQUIRED",
                "Only the main account admin can manage the subscription and payments"));
    }
}
