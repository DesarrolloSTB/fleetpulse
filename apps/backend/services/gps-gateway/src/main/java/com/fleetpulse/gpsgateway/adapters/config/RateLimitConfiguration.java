package com.fleetpulse.gpsgateway.adapters.config;

import com.fleetpulse.websecurity.ApiErrorWriter;
import com.fleetpulse.websecurity.RateLimitFilter;
import com.fleetpulse.websecurity.RateLimitFilter.Client;
import com.fleetpulse.websecurity.RateLimitFilter.Rule;
import java.time.Clock;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import tools.jackson.databind.ObjectMapper;

/** Each device has its own quota, so a faulty GPS does not stop the others (FTW-318). */
@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("fleetpulse.ratelimit.enabled")
class RateLimitConfiguration {

    @Bean
    RateLimitFilter rateLimitFilter(StringRedisTemplate redis, ObjectMapper json,
                                    @Value("${fleetpulse.ratelimit.trusted-hops}") int trustedHops) {
        return new RateLimitFilter(redis, new ApiErrorWriter(json), trustedHops, Clock.systemUTC(), List.of(
                new Rule("tracker", "/api/v1/tracker/{imei}/**", 60, Client.DEVICE),
                new Rule("osmand", "/api/osmand/**", 60, Client.DEVICE)));
    }
}
