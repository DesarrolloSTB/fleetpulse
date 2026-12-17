package com.fleetpulse.apigateway.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Routes allowed through the gateway without a JWT.
 *
 * <p>All other routes return 401 at the edge before reaching any backend.
 * Configured via {@code fleetpulse.gateway.security.public-paths}.
 */
@ConfigurationProperties("fleetpulse.gateway.security")
public record GatewaySecurityProperties(List<String> publicPaths) {

    public GatewaySecurityProperties {
        if (publicPaths == null || publicPaths.isEmpty()) {
            publicPaths = List.of("/actuator/health");
        }
    }
}
