package com.fleetpulse.apigateway.filter;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Security headers applied to every edge response.
 *
 * <p>Applied globally so even 401 responses carry them; existing upstream
 * headers are preserved.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class SecurityHeadersWebFilter implements WebFilter {

    public static final String CSP = "Content-Security-Policy";
    public static final String HSTS = "Strict-Transport-Security";
    public static final String X_CONTENT_TYPE = "X-Content-Type-Options";
    public static final String X_FRAME = "X-Frame-Options";
    public static final String REFERRER = "Referrer-Policy";
    public static final String PERMISSIONS = "Permissions-Policy";

    static final String CSP_VALUE = "default-src 'self'; base-uri 'self'; object-src 'none'; "
        + "frame-ancestors 'self'; form-action 'self'; img-src 'self' data: https:; "
        + "style-src 'self' 'unsafe-inline'; script-src 'self'; connect-src 'self' wss: https:";

    public static final String HSTS_VALUE = "max-age=31536000; includeSubDomains";

    /**
     * The API does not use any of these browser capabilities (OWASP A05):
     * an empty allow-list denies them.
     */
    public static final String PERMISSIONS_VALUE = "camera=(), microphone=(), geolocation=(), payment=(), usb=()";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        HttpHeaders headers = exchange.getResponse().getHeaders();
        setIfAbsent(headers, CSP, CSP_VALUE);
        setIfAbsent(headers, HSTS, HSTS_VALUE);
        setIfAbsent(headers, X_CONTENT_TYPE, "nosniff");
        setIfAbsent(headers, X_FRAME, "DENY");
        setIfAbsent(headers, REFERRER, "strict-origin-when-cross-origin");
        setIfAbsent(headers, PERMISSIONS, PERMISSIONS_VALUE);
        headers.remove(HttpHeaders.SERVER);
        return chain.filter(exchange);
    }

    private static void setIfAbsent(HttpHeaders headers, String name, String value) {
        if (headers.getFirst(name) == null) {
            headers.set(name, value);
        }
    }
}
