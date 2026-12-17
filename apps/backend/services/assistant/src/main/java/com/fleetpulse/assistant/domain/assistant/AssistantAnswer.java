package com.fleetpulse.assistant.domain.assistant;

/** Answer of the fleet assistant and the conversation it belongs to. */
public record AssistantAnswer(String answer, String conversationId) {
}
