package com.fleetpulse.coreapi.adapters.security;

import com.fleetpulse.websecurity.ApiErrorWriter;
import com.fleetpulse.coreapi.application.usecase.CheckWriteAccessUseCase;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.PathContainer;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Blocks every write ({@code POST}, {@code PUT}, {@code PATCH}, {@code DELETE}) of a read-only or
 * canceled account with {@code 403 ACCOUNT_READ_ONLY} (FTW-116, US-18 #4). Reads never stop, and
 * SOS, alerts, the subscription and the payment webhook stay open so the account can ask for
 * help, pay, or receive the gateway confirmation.
 */
class ReadOnlyAccountInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(ReadOnlyAccountInterceptor.class);
    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    private static final List<PathPattern> ALWAYS_ALLOWED = List.of(
            PathPatternParser.defaultInstance.parse("/api/v1/vehicles/{vehicleId}/sos"),
            PathPatternParser.defaultInstance.parse("/api/v1/sos/**"),
            PathPatternParser.defaultInstance.parse("/api/v1/alerts/**"),
            PathPatternParser.defaultInstance.parse("/api/v1/me/phones/{phoneId}"),
            PathPatternParser.defaultInstance.parse("/api/v1/account/subscription"),
            PathPatternParser.defaultInstance.parse("/api/v1/webhooks/payments"),
            PathPatternParser.defaultInstance.parse("/api/internal/**"),
            // FTW-44: GraphQL is read-only (no mutations), so a read-only account may query it.
            PathPatternParser.defaultInstance.parse("/api/v1/graphql"));

    private final CheckWriteAccessUseCase writeAccess;
    private final ApiErrorWriter errors;

    ReadOnlyAccountInterceptor(CheckWriteAccessUseCase writeAccess, ApiErrorWriter errors) {
        this.writeAccess = writeAccess;
        this.errors = errors;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        Authentication user = SecurityContextHolder.getContext().getAuthentication();
        if (READ_METHODS.contains(request.getMethod()) || user == null || isAlwaysAllowed(request)
                || writeAccess.canWrite(user.getName())) {
            return true;
        }
        log.info("Write blocked for read-only account user={} method={} path={}",
                user.getName(), request.getMethod(), request.getRequestURI());
        errors.write(response, HttpStatus.FORBIDDEN.value(), "ACCOUNT_READ_ONLY",
                "The account is read-only until the payment is made");
        return false;
    }

    private static boolean isAlwaysAllowed(HttpServletRequest request) {
        PathContainer path = PathContainer.parsePath(request.getRequestURI());
        return ALWAYS_ALLOWED.stream().anyMatch(pattern -> pattern.matches(path));
    }
}
