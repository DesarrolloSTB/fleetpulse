package com.fleetpulse.coreapi.adapters.security;

import java.util.List;
import java.util.regex.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Web origins allowed to call core-api from a browser, read from {@code CORS_ALLOWED_ORIGINS}
 * (comma separated). Local: {@code http://localhost:5173}; QA: {@code https://qa.<domain>};
 * PROD: {@code https://<domain>}.
 *
 * <p>An empty list, a {@code *} or a value that is not an origin ({@code scheme://host[:port]})
 * stops the startup: an open CORS policy must never reach QA or PROD by mistake. Non-http
 * schemes such as {@code tauri://localhost} (desktop and Android app, FTW-89) are accepted.
 */
@ConfigurationProperties("fleetpulse.cors")
record CorsProperties(List<String> allowedOrigins) {

    private static final Pattern ORIGIN = Pattern.compile("[a-z][a-z0-9+.-]*://[A-Za-z0-9.-]+(:\\d+)?");

    CorsProperties {
        if (allowedOrigins == null || allowedOrigins.isEmpty()) {
            throw new IllegalStateException("Set CORS_ALLOWED_ORIGINS (fleetpulse.cors.allowed-origins)");
        }
        allowedOrigins = allowedOrigins.stream().map(String::trim).filter(origin -> !origin.isEmpty()).toList();
        if (allowedOrigins.isEmpty() || allowedOrigins.contains("*")) {
            throw new IllegalStateException("CORS_ALLOWED_ORIGINS must list explicit origins, never *");
        }
        // An unset variable in QA/PROD arrives as the literal "${CORS_ALLOWED_ORIGINS}".
        for (String origin : allowedOrigins) {
            if (!ORIGIN.matcher(origin).matches()) {
                throw new IllegalStateException("Invalid CORS origin '" + origin + "': set CORS_ALLOWED_ORIGINS");
            }
        }
    }
}
