package com.fleetpulse.websecurity;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * 403 for a valid token whose roles do not allow the action ({@code @PreAuthorize}, contract
 * {@code x-roles}). Keeps the bearer {@code WWW-Authenticate} header and writes the JSON error.
 */
public class JsonAccessDeniedHandler implements AccessDeniedHandler {

    private final AccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
    private final ApiErrorWriter errors;

    public JsonAccessDeniedHandler(ApiErrorWriter errors) {
        this.errors = errors;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException exception) throws IOException, ServletException {
        bearer.handle(request, response, exception);
        errors.write(response, HttpStatus.FORBIDDEN.value(), "FORBIDDEN", "Your role does not allow this action");
    }
}
