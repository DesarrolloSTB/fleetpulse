package com.fleetpulse.coreapi;

import static org.assertj.core.api.Assertions.assertThat;

import com.fleetpulse.coreapi.adapters.in.web.api.model.Health;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

// No Redis or MongoDB in this test: their health checks are off, the contract shape is what counts.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.health.redis.enabled=false", "management.health.mongodb.enabled=false"})
class HealthEndpointTests {

    @LocalServerPort
    private int port;

    @Test
    void healthEndpointReturnsUp() {
        var response = RestClient.create("http://localhost:" + port)
            .get()
            .uri("/actuator/health")
            .retrieve()
            .toEntity(Health.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getStatus()).isEqualTo("UP");
    }
}
