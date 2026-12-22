package com.fleetpulse.assistant.adapters.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("assistant.embedding")
public record AssistantEmbeddingProperties(String provider, String baseUrl, String apiKey, String model, int dimensions) {
    public boolean configured() {
        return "openai".equalsIgnoreCase(provider) && apiKey != null && !apiKey.isBlank();
    }
}
