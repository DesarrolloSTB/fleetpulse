package com.fleetpulse.apigateway.ratelimit;

import java.time.Duration;

import reactor.core.publisher.Mono;

/**
 * Rate-limit counter abstraction so integration tests can substitute an
 * in-memory store when Redis/Docker is unavailable.
 */
public interface RateLimitStore {

    /**
     * Increments the key and sets TTL only on the first increment so the window
     * does not reset on every request.
     *
     * @return current window count, or empty if unavailable.
     */
    Mono<Long> increment(String key, Duration ttl);
}
