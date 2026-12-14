package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ConversationMemoryPort;
import com.fleetpulse.assistant.application.port.out.LoadFleetContextPort;
import com.fleetpulse.assistant.domain.assistant.AssistantAnswer;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * FTW-78: answers one question of the account with the LLM. Builds the system prompt with the
 * fleet context of the subject from the token, replays the bounded conversation history and
 * stores the new turn. The account/user id always comes from the JWT, never from the request.
 */
public class AskAssistantUseCase {

    static final String SYSTEM_PROMPT = """
            You are FleetPulse's fleet assistant. Answer only from the provided context; \
            if the context does not contain the answer, say that you don't know.
            Context:
            %s
            """;

    private final ChatModelPort chatModel;
    private final LoadFleetContextPort fleetContext;
    private final ConversationMemoryPort memory;

    public AskAssistantUseCase(
            ChatModelPort chatModel,
            LoadFleetContextPort fleetContext,
            ConversationMemoryPort memory) {
        this.chatModel = chatModel;
        this.fleetContext = fleetContext;
        this.memory = memory;
    }

    public AssistantAnswer execute(String subject, String question, String conversationId) {
        String id = conversationId == null || conversationId.isBlank()
                ? UUID.randomUUID().toString()
                : conversationId;

        // The memory key includes the subject: a conversationId from another user starts a new,
        // empty conversation instead of reading theirs.
        String memoryKey = subject + "/" + id;

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(new ChatMessage(
                ChatMessage.Role.SYSTEM, SYSTEM_PROMPT.formatted(fleetContext.loadFor(subject))));
        messages.addAll(memory.history(memoryKey));
        messages.add(new ChatMessage(ChatMessage.Role.USER, question));

        String answer = chatModel.complete(messages);

        memory.append(memoryKey,
                new ChatMessage(ChatMessage.Role.USER, question),
                new ChatMessage(ChatMessage.Role.ASSISTANT, answer));
        return new AssistantAnswer(answer, id);
    }
}
