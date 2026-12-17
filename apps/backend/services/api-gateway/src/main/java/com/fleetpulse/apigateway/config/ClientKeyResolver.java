package com.fleetpulse.apigateway.config;

import com.fleetpulse.apigateway.ratelimit.RedisWindowRateLimiter;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.context.annotation.Primary;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * Rate limit key resolver producing {@code ratelimit:{scope}:{key}:{window}}.
 *
 * <p>Precedence:
 * <ol>
 *   <li>IMEI in {@code X-IMEI}, query param {@code imei}, or {@code id} on {@code /api/osmand}.</li>
 *   <li>Authenticated user (JWT {@code sub}).</li>
 *   <li>Client IP, taking the first entry of {@code X-Forwarded-For} when behind a proxy.</li>
 * </ol>
 */
@Component("keyResolver")
@Primary
public class ClientKeyResolver implements KeyResolver {

    public static final String HEADER_IMEI = "X-IMEI";

    @Override
    public Mono<String> resolve(ServerWebExchange exchange) {
        ServerHttpRequest request = exchange.getRequest();

        String imei = request.getHeaders().getFirst(HEADER_IMEI);
        if (imei == null || imei.isBlank()) {
            imei = request.getQueryParams().getFirst("imei");
        }
        // OsmAnd / Traccar Client send the IMEI as `id`. Only on that route: elsewhere
        // `id` is an ordinary parameter and must not pick the caller's bucket.
        if ((imei == null || imei.isBlank()) && request.getPath().value().startsWith("/api/osmand")) {
            imei = request.getQueryParams().getFirst("id");
        }
        if (imei != null && !imei.isBlank()) {
            return Mono.just("imei:" + RedisWindowRateLimiter.sanitize(imei));
        }

        return exchange.getPrincipal()
            .map(principal -> "user:" + RedisWindowRateLimiter.sanitize(principal.getName()))
            .defaultIfEmpty("ip:" + RedisWindowRateLimiter.sanitize(clientIp(request)));
    }

    static String clientIp(ServerHttpRequest request) {
        String forwarded = request.getHeaders().getFirst("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        if (request.getRemoteAddress() != null && request.getRemoteAddress().getAddress() != null) {
            return request.getRemoteAddress().getAddress().getHostAddress();
        }
        return "unknown";
    }
}
