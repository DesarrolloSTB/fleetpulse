package com.fleetpulse.coreapi.support;

import java.util.Map;
import java.util.UUID;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * FTW-55: live state rows in Redis with the same key and fields that the GPS ingestion writes
 * (Confluence 5.3): hash {@code vehicle:<id>:state} with lat, lng, speed, heading and last_seen.
 */
public final class RedisFixtures {

    private RedisFixtures() {
    }

    /** Removes every key, so each test starts with an empty Redis. */
    public static void clear(StringRedisTemplate redis) {
        redis.execute((RedisCallback<Void>) connection -> {
            connection.serverCommands().flushAll();
            return null;
        });
    }

    public static void writeLiveState(StringRedisTemplate redis, UUID vehicleId, Map<String, String> fields) {
        redis.opsForHash().putAll("vehicle:" + vehicleId + ":state", fields);
    }
}
