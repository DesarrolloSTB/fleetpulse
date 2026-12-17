package com.fleetpulse.coreapi.adapters.in.websocket;

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.PatternTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

/**
 * Subscribes core-api to the Redis channels of 5.3; every replica gets every message.
 *
 * <p>On by default. Only the tests without a Redis container turn it off
 * ({@code fleetpulse.websocket.redis-forwarding=false}, see build.gradle.kts), because the
 * subscription needs Redis at startup.
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty(name = "fleetpulse.websocket.redis-forwarding", matchIfMissing = true)
class RedisChannelsConfig {

    @Bean
    RedisMessageListenerContainer redisChannels(RedisConnectionFactory redis, RedisChannelForwarder forwarder) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(redis);
        RedisChannelForwarder.CHANNEL_PATTERNS
                .forEach(pattern -> container.addMessageListener(forwarder, new PatternTopic(pattern)));
        return container;
    }
}
