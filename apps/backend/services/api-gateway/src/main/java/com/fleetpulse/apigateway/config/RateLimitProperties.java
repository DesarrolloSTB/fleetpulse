package com.fleetpulse.apigateway.config;

import java.util.HashMap;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Per-route request rate limits using key format {@code ratelimit:{scope}:{key}:{window}}.
 *
 * <p>{@code scope} is the gateway route id, {@code key} comes from {@code KeyResolver}
 * (IMEI, user, or IP), and {@code window} is the bucket number.
 */
@ConfigurationProperties("fleetpulse.ratelimit")
public class RateLimitProperties {

    /** Window length in seconds. */
    private long windowSeconds = 60;

    /** Default per-window limit for routes without an explicit entry. */
    private int defaultRate = 20;

    /** Per-window limit keyed by gateway route id. */
    private Map<String, Integer> routes = new HashMap<>();

    public long getWindowSeconds() {
        return windowSeconds;
    }

    public void setWindowSeconds(long windowSeconds) {
        this.windowSeconds = windowSeconds;
    }

    public int getDefaultRate() {
        return defaultRate;
    }

    public void setDefaultRate(int defaultRate) {
        this.defaultRate = defaultRate;
    }

    public Map<String, Integer> getRoutes() {
        return routes;
    }

    public void setRoutes(Map<String, Integer> routes) {
        this.routes = routes;
    }
}
