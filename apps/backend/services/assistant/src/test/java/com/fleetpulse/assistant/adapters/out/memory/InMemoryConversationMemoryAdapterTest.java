package com.fleetpulse.assistant.adapters.out.memory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.List;
import org.junit.jupiter.api.Test;

class InMemoryConversationMemoryAdapterTest {

    private static ChatMessage user(String text) {
        return new ChatMessage(ChatMessage.Role.USER, text);
    }

    private static ChatMessage assistant(String text) {
        return new ChatMessage(ChatMessage.Role.ASSISTANT, text);
    }

    @Test
    void unknownConversationHasEmptyHistory() {
        InMemoryConversationMemoryAdapter memory = new InMemoryConversationMemoryAdapter(10, 100);
        assertTrue(memory.history("nope").isEmpty());
    }

    @Test
    void keepsOnlyTheLastNTurnsPerConversation() {
        InMemoryConversationMemoryAdapter memory = new InMemoryConversationMemoryAdapter(2, 100);

        for (int i = 1; i <= 4; i++) {
            memory.append("c1", user("q" + i), assistant("a" + i));
        }

        // 2 turns = 4 messages, oldest dropped first
        assertEquals(List.of(user("q3"), assistant("a3"), user("q4"), assistant("a4")),
                memory.history("c1"));
    }

    @Test
    void evictsTheOldestConversationWhenTheMapIsFull() {
        InMemoryConversationMemoryAdapter memory = new InMemoryConversationMemoryAdapter(10, 2);

        memory.append("c1", user("q1"), assistant("a1"));
        memory.append("c2", user("q2"), assistant("a2"));
        memory.append("c3", user("q3"), assistant("a3"));

        assertTrue(memory.history("c1").isEmpty(), "oldest conversation evicted");
        assertEquals(2, memory.history("c2").size());
        assertEquals(2, memory.history("c3").size());
    }

    @Test
    void rejectsNonPositiveBounds() {
        assertThrows(IllegalArgumentException.class, () -> new InMemoryConversationMemoryAdapter(0, 100));
        assertThrows(IllegalArgumentException.class, () -> new InMemoryConversationMemoryAdapter(10, 0));
    }
}
