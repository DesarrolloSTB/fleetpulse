package com.fleetpulse.assistant.adapters.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Bounds of the in-memory conversation memory (FTW-78), from {@code ASSISTANT_MEMORY_*} env vars. */
@ConfigurationProperties("assistant.memory")
record AssistantMemoryProperties(int maxTurnsPerConversation, int maxConversations) {
}
