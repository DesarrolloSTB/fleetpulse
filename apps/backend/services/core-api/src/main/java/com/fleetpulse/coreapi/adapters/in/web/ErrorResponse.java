package com.fleetpulse.coreapi.adapters.in.web;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.Map;

/** {@code Error} of the contract: {@code code}, {@code message} and optional {@code details}. */
record ErrorResponse(String code, String message,
                     @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, Object> details) {

    ErrorResponse(String code, String message) {
        this(code, message, Map.of());
    }
}
