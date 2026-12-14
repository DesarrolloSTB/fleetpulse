package com.fleetpulse.assistant.adapters.out.memory;

import com.fleetpulse.assistant.application.port.out.ConversationMemoryPort;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * FTW-78: conversation memory in a map, bounded in both directions: at most
 * {@code maxTurnsPerConversation} turns (2 messages each) per conversation, oldest turns first
 * out, and at most {@code maxConversations} conversations, the least recently used one evicted (access order).
 * Per-instance and lost on restart; persistent memory belongs with FTW-80.
 */
public class InMemoryConversationMemoryAdapter implements ConversationMemoryPort {

    private final int maxMessagesPerConversation;
    private final int maxConversations;

    private final Map<String, Deque<ChatMessage>> conversations = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<ChatMessage>> eldest) {
            return size() > maxConversations;
        }
    };

    public InMemoryConversationMemoryAdapter(int maxTurnsPerConversation, int maxConversations) {
        if (maxTurnsPerConversation < 1 || maxConversations < 1) {
            throw new IllegalArgumentException("memory bounds must be at least 1");
        }
        this.maxMessagesPerConversation = maxTurnsPerConversation * 2;
        this.maxConversations = maxConversations;
    }

    @Override
    public synchronized List<ChatMessage> history(String conversationId) {
        Deque<ChatMessage> turns = conversations.get(conversationId);
        return turns == null ? List.of() : List.copyOf(turns);
    }

    @Override
    public synchronized void append(String conversationId, ChatMessage userMessage, ChatMessage assistantMessage) {
        Deque<ChatMessage> turns = conversations.computeIfAbsent(conversationId, key -> new ArrayDeque<>());
        turns.addLast(userMessage);
        turns.addLast(assistantMessage);
        while (turns.size() > maxMessagesPerConversation) {
            turns.removeFirst();
        }
    }
}
