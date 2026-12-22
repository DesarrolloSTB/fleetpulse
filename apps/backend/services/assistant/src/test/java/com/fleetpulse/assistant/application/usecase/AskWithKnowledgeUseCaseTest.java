package com.fleetpulse.assistant.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fleetpulse.assistant.adapters.out.memory.InMemoryConversationMemoryAdapter;
import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.KnowledgePort;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class AskWithKnowledgeUseCaseTest {
    @Test
    void includesRetrievedTextInPromptAndReturnsItsSource() {
        UUID accountId = UUID.randomUUID();
        KnowledgeResult result = new KnowledgeResult("knowledge/map.md#status", "Vehicles can be parked.", 0.9);
        EmbeddingPort embeddings = new EmbeddingPort() {
            @Override public boolean isAvailable() { return true; }
            @Override public float[] embed(String text) { return new float[] {1}; }
        };
        KnowledgePort knowledge = new KnowledgePort() {
            @Override public Optional<UUID> accountForSubject(String subject) { return Optional.of(accountId); }
            @Override public Optional<String> textForSource(String source) { return Optional.empty(); }
            @Override public void save(com.fleetpulse.assistant.domain.assistant.KnowledgeDocument doc, float[] vector) {}
            @Override public List<KnowledgeResult> search(
                    UUID account, float[] vector, int limit, double minimumScore) { return List.of(result); }
        };
        AtomicReference<List<ChatMessage>> sent = new AtomicReference<>();
        ChatModelPort chat = messages -> {
            sent.set(messages);
            return "Vehicles can be parked.";
        };
        AskAssistantUseCase ask = new AskAssistantUseCase(
                chat,
                new InMemoryConversationMemoryAdapter(10, 10),
                embeddings,
                new SearchKnowledgeUseCase(embeddings, knowledge, 0.2, 5));

        var answer = ask.execute("account-user", "What status can a vehicle have?", null);

        assertTrue(sent.get().getFirst().text().contains("Vehicles can be parked."));
        assertEquals("knowledge/map.md#status", answer.sources().getFirst().source());
        assertEquals("Vehicles can be parked.", answer.sources().getFirst().snippet());
    }
}
