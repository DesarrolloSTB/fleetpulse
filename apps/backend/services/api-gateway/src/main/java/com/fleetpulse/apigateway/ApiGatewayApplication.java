package com.fleetpulse.apigateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * FleetPulse API Gateway: single HTTP edge for the API.
 *
 * <p>Validates Keycloak JWTs, applies Redis-backed rate limiting, routes to
 * core-api and gps-gateway, and adds security headers and X-Request-Id.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class ApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ApiGatewayApplication.class, args);
    }
}
