package com.fleetpulse.assistant.domain.assistant;

/** One message of a conversation with the LLM: the system prompt, a user question or an assistant answer. */
public record ChatMessage(Role role, String text) {

    public enum Role {
        SYSTEM, USER, ASSISTANT
    }
}
