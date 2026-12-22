package com.fleetpulse.coreapi.adapters.out.redis;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.json.JsonMapper;

/** Sends each changed alert to {@code account.{id}.alerts}, the channel that the WebSocket forwards. */
@Component
class RedisAlertPublisher {
    private static final Logger log = LoggerFactory.getLogger(RedisAlertPublisher.class);

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    RedisAlertPublisher(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    @TransactionalEventListener
    void publish(AlertChanged event) {
        try {
            redis.convertAndSend("account." + event.accountId() + ".alerts", json.writeValueAsString(event.alert()));
        } catch (RuntimeException e) {
            // The alert is already saved: the clients see it in the next GET /v1/alerts.
            log.warn("Alert saved but not published alert={}", event.alert().id(), e);
        }
    }
}
