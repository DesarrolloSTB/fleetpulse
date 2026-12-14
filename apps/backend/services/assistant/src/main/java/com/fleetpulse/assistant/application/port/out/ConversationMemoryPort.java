package com.fleetpulse.assistant.application.port.out;

import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.List;

/** Outbound port: conversation history keyed by conversationId, bounded by the adapter. */
public interface ConversationMemoryPort {

    List<ChatMessage> history(String conversationId);

    void append(String conversationId, ChatMessage userMessage, ChatMessage assistantMessage);
}
