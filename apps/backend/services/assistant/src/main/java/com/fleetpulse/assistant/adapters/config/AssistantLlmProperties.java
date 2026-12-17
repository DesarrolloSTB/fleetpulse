package com.fleetpulse.assistant.adapters.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * LLM provider of the assistant (FTW-78), all values from {@code ASSISTANT_LLM_*} env vars.
 * {@code provider=openai} builds an OpenAI-compatible chat model, so any OpenAI-compatible
 * endpoint works (OpenAI, vLLM, Ollama {@code /v1}, LM Studio, ...); {@code provider=none}
 * (the default) runs the service without an API key and {@code /assistant/ask} answers 503
 * {@code ASSISTANT_UNAVAILABLE}. Needed for tests and for local runs without a key.
 */
@ConfigurationProperties("assistant.llm")
record AssistantLlmProperties(String provider, String baseUrl, String apiKey, String model) {
}
