package com.fleetpulse.assistant.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fleetpulse.assistant.adapters.out.memory.InMemoryConversationMemoryAdapter;
import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ConversationMemoryPort;
import com.fleetpulse.assistant.application.port.out.LoadFleetContextPort;
import com.fleetpulse.assistant.domain.assistant.AssistantAnswer;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AskAssistantUseCaseTest {

    private static final String CONTEXT = "vehicles of the account: DEMO-001 online, DEMO-002 offline";

    /** Fake ChatModelPort that captures the prompt and answers with a fixed text. */
    private static final class FakeChatModel implements ChatModelPort {
        final List<ChatMessage> captured = new ArrayList<>();
        String answer = "DEMO-001 is online";

        @Override
        public String complete(List<ChatMessage> messages) {
            captured.addAll(messages);
            return answer;
        }
    }

    private final FakeChatModel chatModel = new FakeChatModel();
    private final LoadFleetContextPort fleetContext = subject -> CONTEXT + " (subject " + subject + ")";
    private final ConversationMemoryPort memory = new InMemoryConversationMemoryAdapter(10, 100);
    private final AskAssistantUseCase useCase = new AskAssistantUseCase(chatModel, fleetContext, memory);

    @Test
    void buildsSystemPromptWithContextAndUserMessage() {
        AssistantAnswer answer = useCase.execute("user-1", "Is DEMO-001 online?", null);

        assertEquals("DEMO-001 is online", answer.answer());
        assertNotNull(answer.conversationId());

        ChatMessage system = chatModel.captured.get(0);
        assertEquals(ChatMessage.Role.SYSTEM, system.role());
        assertTrue(system.text().contains("FleetPulse's fleet assistant"), "system prompt identity");
        assertTrue(system.text().contains("don't know"), "system prompt must say it doesn't know outside the context");
        assertTrue(system.text().contains(CONTEXT), "system prompt must contain the fleet context");
        assertTrue(system.text().contains("user-1"), "context is loaded for the token subject");

        ChatMessage last = chatModel.captured.get(chatModel.captured.size() - 1);
        assertEquals(ChatMessage.Role.USER, last.role());
        assertEquals("Is DEMO-001 online?", last.text());
    }

    @Test
    void keepsGivenConversationIdAndReplaysHistoryOnNextTurn() {
        AssistantAnswer first = useCase.execute("user-1", "First question", "conv-1");
        assertEquals("conv-1", first.conversationId());

        chatModel.captured.clear();
        chatModel.answer = "Second answer";
        AssistantAnswer second = useCase.execute("user-1", "Second question", "conv-1");

        assertEquals("conv-1", second.conversationId());
        assertEquals("Second answer", second.answer());
        // system + first turn (user + assistant) + new question
        assertEquals(4, chatModel.captured.size());
        assertEquals(new ChatMessage(ChatMessage.Role.USER, "First question"), chatModel.captured.get(1));
        assertEquals(new ChatMessage(ChatMessage.Role.ASSISTANT, "DEMO-001 is online"), chatModel.captured.get(2));
        assertEquals(new ChatMessage(ChatMessage.Role.USER, "Second question"),
                chatModel.captured.get(chatModel.captured.size() - 1));
    }

    @Test
    void generatesConversationIdWhenOmittedAndStoresTheTurn() {
        AssistantAnswer answer = useCase.execute("user-1", "Hello", null);

        assertNotNull(answer.conversationId());
        List<ChatMessage> stored = memory.history("user-1/" + answer.conversationId());
        assertEquals(List.of(
                new ChatMessage(ChatMessage.Role.USER, "Hello"),
                new ChatMessage(ChatMessage.Role.ASSISTANT, "DEMO-001 is online")), stored);
    }
}
