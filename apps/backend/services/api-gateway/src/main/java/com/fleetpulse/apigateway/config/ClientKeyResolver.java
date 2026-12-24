package com.fleetpulse.apigateway.config;

import java.net.InetSocketAddress;

import com.fleetpulse.apigateway.ratelimit.RedisWindowRateLimiter;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.support.ipresolver.XForwardedRemoteAddressResolver;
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
 *   <li>IMEI in {@code X-IMEI}, query param {@code imei}, or {@code id} — only on the
 *       {@code /api/osmand} and {@code /api/v1/tracker} routes, where the device identifies
 *       the caller. Elsewhere a made-up IMEI must not pick a new bucket.</li>
 *   <li>Authenticated user (JWT {@code sub}).</li>
 *   <li>Client IP via {@code XForwardedRemoteAddressResolver}, trusting only the configured
 *       number of proxy hops ({@code fleetpulse.ratelimit.trusted-hops}).</li>
 * </ol>
 */
@Component("keyResolver")
@Primary
public class ClientKeyResolver implements KeyResolver {

    public static final String HEADER_IMEI = "X-IMEI";

    private final XForwardedRemoteAddressResolver remoteAddressResolver;

    public ClientKeyResolver(RateLimitProperties properties) {
        this.remoteAddressResolver = XForwardedRemoteAddressResolver.maxTrustedIndex(properties.getTrustedHops());
    }

    @Override
    public Mono<String> resolve(ServerWebExchange exchange) {
        ServerHttpRequest request = exchange.getRequest();

        // OsmAnd / Traccar Client send the IMEI as `X-IMEI`, `imei` or `id`. Only on those two
        // route families: elsewhere an IMEI is an ordinary value and must not pick the bucket.
        String path = request.getPath().value();
        if (path.startsWith("/api/osmand") || path.startsWith("/api/v1/tracker")) {
            String imei = request.getHeaders().getFirst(HEADER_IMEI);
            if (imei == null || imei.isBlank()) {
                imei = request.getQueryParams().getFirst("imei");
            }
            if (imei == null || imei.isBlank()) {
                imei = request.getQueryParams().getFirst("id");
            }
            if (imei != null && !imei.isBlank()) {
                return Mono.just("imei:" + RedisWindowRateLimiter.sanitize(imei));
            }
        }

        return exchange.getPrincipal()
            .map(principal -> "user:" + RedisWindowRateLimiter.sanitize(principal.getName()))
            .defaultIfEmpty("ip:" + RedisWindowRateLimiter.sanitize(clientIp(exchange)));
    }

    private String clientIp(ServerWebExchange exchange) {
        InetSocketAddress address = remoteAddressResolver.resolve(exchange);
        return address == null ? "unknown" : address.getHostString();
    }
}