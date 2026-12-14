package com.fleetpulse.apigateway.ratelimit;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Redis {@code INCR + EXPIRE} counter for rate limiting.
 *
 * <p>Expiration is set only on the first increment so subsequent requests within
 * the window do not reset the TTL.
 */
@Component
public class RedisRateLimitStore implements RateLimitStore {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitStore.class);

    private final ReactiveStringRedisTemplate redis;

    public RedisRateLimitStore(ReactiveStringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public Mono<Long> increment(String key, Duration ttl) {
        return redis.opsForValue()
            .increment(key)
            .flatMap(count -> {
                if (count != null && count == 1L) {
                    return redis.expire(key, ttl).thenReturn(count);
                }
                return Mono.just(count);
            })
            .onErrorResume(error -> {
                // Fail-open: with Redis down the gateway must not block traffic.
                log.warn("rate limit unavailable, allowing request: key={} cause={}",
                    key, error.toString());
                return Mono.just(0L);
            });
    }
}
