package com.fleetpulse.assistant.domain.assistant;

import java.util.List;

/** Answer of the fleet assistant and the sources used to make it. */
public record AssistantAnswer(String answer, String conversationId, List<AnswerSource> sources) {
}
