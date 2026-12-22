package com.fleetpulse.apigateway;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The customer tracking page polls every 5 s, that is 12 requests per minute (FTW-62),
 * so the {@code track} route must allow at least 12 per minute or the page shows a
 * permanent "Could not load the vehicle" (FTW-62 audit fix).
 */
class RateLimitRoutesTest {

    @Test
    @SuppressWarnings("unchecked")
    void trackRouteAllowsTheCustomerPagePollingRate() throws Exception {
        Map<String, Object> root;
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.yml"))) {
            root = (Map<String, Object>) new Yaml().load(in);
        }
        Map<String, Object> fleetpulse = (Map<String, Object>) root.get("fleetpulse");
        Map<String, Object> ratelimit = (Map<String, Object>) fleetpulse.get("ratelimit");
        Map<String, Object> routes = (Map<String, Object>) ratelimit.get("routes");
        assertThat(((Number) routes.get("track")).intValue()).isGreaterThanOrEqualTo(12);
    }
}