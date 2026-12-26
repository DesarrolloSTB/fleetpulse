package com.fleetpulse.apigateway;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.Yaml;

import static org.assertj.core.api.Assertions.assertThat;

/** The limits per minute leave room for what the pages really ask. */
class RateLimitRoutesTest {

    /** The page of the customer polls every 5 s (FTW-62): with less, it shows a permanent error. */
    @Test
    void trackRouteAllowsTheCustomerPagePollingRate() throws Exception {
        assertThat(limitOf("track")).isGreaterThanOrEqualTo(12);
    }

    /** A person who goes through every screen makes 50 requests per minute (FTW-317), here on two devices. */
    @Test
    void apiRouteAllowsOnePersonOnTwoDevices() throws Exception {
        assertThat(limitOf("api")).isGreaterThanOrEqualTo(2 * 50);
    }

    @SuppressWarnings("unchecked")
    private static int limitOf(String route) throws Exception {
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.yml"))) {
            Map<String, Map<String, Map<String, Map<String, Integer>>>> root = new Yaml().load(in);
            return root.get("fleetpulse").get("ratelimit").get("routes").get(route);
        }
    }
}
