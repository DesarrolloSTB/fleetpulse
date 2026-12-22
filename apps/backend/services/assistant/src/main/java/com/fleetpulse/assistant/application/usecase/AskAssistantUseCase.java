package com.fleetpulse.assistant.application.usecase;

import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ConversationMemoryPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.domain.assistant.AnswerSource;
import com.fleetpulse.assistant.domain.assistant.AssistantAnswer;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import com.fleetpulse.assistant.domain.assistant.KnowledgeResult;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * FTW-78: answers one question with the LLM, using retrieved documents and bounded conversation
 * history. The account/user id always comes from the JWT, never from the request.
 */
public class AskAssistantUseCase {

    static final String SYSTEM_PROMPT = """
            You are FleetPulse's fleet assistant. Answer only from the provided context and never guess.
            If no context contains relevant information, say: "There is no information about that in your account."
            If the context is relevant but does not answer the question, say that you don't know.
            Context:
            %s
            """;

    private final ChatModelPort chatModel;
    private final ConversationMemoryPort memory;
    private final EmbeddingPort embeddings;
    private final SearchKnowledgeUseCase searchKnowledge;

    public AskAssistantUseCase(
            ChatModelPort chatModel,
            ConversationMemoryPort memory,
            EmbeddingPort embeddings,
            SearchKnowledgeUseCase searchKnowledge) {
        this.chatModel = chatModel;
        this.memory = memory;
        this.embeddings = embeddings;
        this.searchKnowledge = searchKnowledge;
    }

    public AssistantAnswer execute(String subject, String question, String conversationId) {
        String id = conversationId == null || conversationId.isBlank()
                ? UUID.randomUUID().toString()
                : conversationId;

        // The memory key includes the subject: a conversationId from another user starts a new,
        // empty conversation instead of reading theirs.
        String memoryKey = subject + "/" + id;

        List<KnowledgeResult> found = embeddings.isAvailable()
                ? searchKnowledge.execute(subject, question)
                : List.of();
        String context = found.stream()
                .map(result -> result.source() + "\n" + result.text())
                .reduce("", (left, right) -> left + right + "\n");

        List<ChatMessage> messages = new ArrayList<>();
        messages.add(new ChatMessage(
                ChatMessage.Role.SYSTEM, SYSTEM_PROMPT.formatted(context)));
        messages.addAll(memory.history(memoryKey));
        messages.add(new ChatMessage(ChatMessage.Role.USER, question));

        String answer = chatModel.complete(messages);

        memory.append(memoryKey,
                new ChatMessage(ChatMessage.Role.USER, question),
                new ChatMessage(ChatMessage.Role.ASSISTANT, answer));
        List<AnswerSource> sources = found.stream()
                .map(result -> new AnswerSource(result.source(), result.snippet()))
                .toList();
        return new AssistantAnswer(answer, id, sources);
    }
}
