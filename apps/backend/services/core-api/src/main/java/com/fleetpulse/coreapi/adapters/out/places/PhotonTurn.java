package com.fleetpulse.coreapi.adapters.out.places;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Photon is free and asks for fair use: one request at a time and one second between them, for all the copies of
 * core-api.
 */
final class PhotonTurn {
    private static final Logger log = LoggerFactory.getLogger(PhotonTurn.class);
    private static final String TURN = "places:turn";
    private static final int TRIES = 30;

    private final StringRedisTemplate redis;

    PhotonTurn(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /**
     * It waits up to 3 seconds for its turn to ask. Another request can save the same answer while this one waits.
     * It never fails: without an answer it is empty.
     */
    <T> Optional<T> savedOrAsk(Supplier<Optional<T>> saved, Supplier<Optional<T>> ask) {
        try {
            for (int i = 0; i < TRIES; i++) {
                Optional<T> answer = saved.get();
                if (answer.isPresent()) {
                    return answer;
                }
                if (take()) {
                    answer = ask.get();
                    redis.expire(TURN, Duration.ofSeconds(1)); // the next request waits one second
                    return answer;
                }
                Thread.sleep(100);
            }
            log.warn("Too many new places to ask now");
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException failure) {
            log.warn("No place: {}", failure.getMessage());
        }
        return Optional.empty();
    }

    private boolean take() {
        return Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(TURN, "1", PhotonClient.TIMEOUT.multipliedBy(2)));
    }
}
