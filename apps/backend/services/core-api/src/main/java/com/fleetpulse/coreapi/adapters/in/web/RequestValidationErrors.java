package com.fleetpulse.coreapi.adapters.in.web;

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
}
