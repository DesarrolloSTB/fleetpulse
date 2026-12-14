package com.fleetpulse.apigateway.ratelimit;

import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fleetpulse.apigateway.config.RateLimitProperties;
import org.springframework.cloud.gateway.filter.ratelimit.RateLimiter;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * {@code RequestRateLimiter} using keys of the form
 * {@code ratelimit:{scope}:{key}:{window}}.
 *
 * <p>Registered as {@code rateLimiter} with {@code @Primary} so
 * {@code RequestRateLimiterGatewayFilterFactory} picks it over Spring Cloud
 * Gateway's default {@code redisRateLimiter}.
 */
@Component("rateLimiter")
@Primary
public class RedisWindowRateLimiter implements RateLimiter<Object> {

    static final String KEY_PREFIX = "ratelimit:";
    static final String HEADER_LIMIT = "X-RateLimit-Limit";
    static final String HEADER_REMAINING = "X-RateLimit-Remaining";
    static final String HEADER_RETRY_AFTER = "Retry-After";

    private final RateLimitStore store;
    private final RateLimitProperties properties;

    public RedisWindowRateLimiter(RateLimitStore store, RateLimitProperties properties) {
        this.store = store;
        this.properties = properties;
    }

    @Override
    public Mono<Response> isAllowed(String routeId, String key) {
        String scope = (routeId == null || routeId.isBlank()) ? "default" : routeId;
        int limit = Math.max(1, properties.getRoutes().getOrDefault(scope, properties.getDefaultRate()));
        long window = Math.max(1, properties.getWindowSeconds());
        long bucket = Instant.now().getEpochSecond() / window;

        String redisKey = KEY_PREFIX + scope + ":" + sanitize(key) + ":" + bucket;
        return store.increment(redisKey, Duration.ofSeconds(window))
            .map(count -> response(count, limit, bucket, window))
            // No data means allow (fail-open), same as a Redis error.
            .defaultIfEmpty(response(0L, limit, bucket, window));
    }

    private Response response(long count, int limit, long bucket, long window) {
        long remaining = Math.max(0L, limit - count);
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put(HEADER_LIMIT, String.valueOf(limit));
        headers.put(HEADER_REMAINING, String.valueOf(remaining));
        if (remaining == 0L) {
            long now = Instant.now().getEpochSecond();
            headers.put(HEADER_RETRY_AFTER, String.valueOf(Math.max(1, (bucket + 1) * window - now)));
        }
        // Allowed while count <= limit: with limit=1 the first request passes and the second gets 429.
        return new Response(count <= limit, headers);
    }

    /** Replaces characters outside {@code [A-Za-z0-9:._-]} so keys stay safe. */
    public static String sanitize(String key) {
        if (key == null || key.isBlank()) {
            return "anonymous";
        }
        String safe = key.replaceAll("[^A-Za-z0-9:._-]", "_");
        return safe.length() > 80 ? safe.substring(0, 80) : safe;
    }

    @Override
    public Map<String, Object> getConfig() {
        return Collections.emptyMap();
    }

    @Override
    public Class<Object> getConfigClass() {
        return Object.class;
    }

    @Override
    public Object newConfig() {
        return new Object();
    }
}
