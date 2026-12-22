package com.fleetpulse.assistant.adapters.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("assistant.rag")
public record AssistantRagProperties(double minimumScore, int defaultLimit) {
}
