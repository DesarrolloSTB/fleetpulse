package com.fleetpulse.assistant.adapters.in.web;

import com.fleetpulse.assistant.application.port.out.ChatModelUnavailableException;
import com.fleetpulse.assistant.application.port.out.EmbeddingUnavailableException;
import com.fleetpulse.assistant.domain.mcp.FleetToolException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.server.ResponseStatusException;

/**
 * Answers request errors (400 and the like) with the {@code Error} schema of
 * {@code packages/api-contract/components.yaml}: {@code code} and {@code message}. 401/403 are
 * written by the security entry point and access-denied handler instead.
 */
@RestControllerAdvice
class ApiExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> handleStatus(ResponseStatusException ex) {
        int value = ex.getStatusCode().value();
        HttpStatus status = HttpStatus.resolve(value);
        String code = status != null ? status.name() : "ERROR";
        String message = ex.getReason() != null ? ex.getReason() : code;
        return ResponseEntity.status(value).body(errorBody(code, message));
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    ResponseEntity<Map<String, String>> handleUnreadable(HttpMessageNotReadableException ex) {
        return ResponseEntity.badRequest()
                .body(errorBody("MALFORMED_JSON", "The request body is not valid JSON"));
    }

    @ExceptionHandler({ChatModelUnavailableException.class, EmbeddingUnavailableException.class})
    ResponseEntity<Map<String, String>> handleNoModel(RuntimeException ex) {
        if (ex.getCause() != null) {
            log.warn("AI model call failed", ex.getCause());
        }
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .body(errorBody("ASSISTANT_UNAVAILABLE", ex.getMessage()));
    }

    /** The plan or the status of the account does not include the assistant. */
    @ExceptionHandler(FleetToolException.class)
    ResponseEntity<Map<String, String>> handleNotAllowed(FleetToolException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(errorBody(ex.reason().name(), ex.getMessage()));
    }

    private static Map<String, String> errorBody(String code, String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        return body;
    }
}
