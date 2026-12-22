package com.fleetpulse.coreapi.adapters.config;

import java.net.URI;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Lazy;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;

@Configuration
class DynamoConfiguration {
    @Bean
    @Lazy
    DynamoDbClient auditClient(@Value("${DYNAMODB_ENDPOINT:}") String endpoint) {
        // The write runs inside the user's request: a slow DynamoDB must not block it.
        var builder = DynamoDbClient.builder()
                .overrideConfiguration(config -> config.apiCallTimeout(Duration.ofSeconds(2)));
        if (!endpoint.isBlank()) {
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }
}
