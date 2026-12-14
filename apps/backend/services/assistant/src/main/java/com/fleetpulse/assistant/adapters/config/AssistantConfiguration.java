package com.fleetpulse.assistant.adapters.config;

import com.fleetpulse.assistant.adapters.out.context.StubFleetContextAdapter;
import com.fleetpulse.assistant.adapters.out.llm.SpringAiChatModelAdapter;
import com.fleetpulse.assistant.adapters.out.memory.InMemoryConversationMemoryAdapter;
import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ChatModelUnavailableException;
import com.fleetpulse.assistant.application.port.out.ConversationMemoryPort;
import com.fleetpulse.assistant.application.port.out.LoadFleetContextPort;
import com.fleetpulse.assistant.application.usecase.AskAssistantUseCase;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Wires the hexagon of the assistant (FTW-78, ADR-016): the use case with its ports, and the
 * {@link ChatModelPort} adapter over a Spring AI {@link ChatClient}.
 *
 * <p>The {@code OpenAiChatModel} is built here from {@code ASSISTANT_LLM_*} instead of the Spring
 * AI auto-configuration (disabled in application.yml), so the service starts without an API key
 * when {@code assistant.llm.provider=none} (tests, local runs without a key): the fallback port
 * throws {@link ChatModelUnavailableException} and the API answers 503 ASSISTANT_UNAVAILABLE.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({AssistantLlmProperties.class, AssistantMemoryProperties.class})
class AssistantConfiguration {

    @Bean
    ChatModelPort chatModelPort(AssistantLlmProperties llm) {
        if (!"openai".equalsIgnoreCase(llm.provider())) {
            return messages -> {
                throw new ChatModelUnavailableException();
            };
        }
        if (llm.apiKey() == null || llm.apiKey().isBlank()) {
            throw new IllegalStateException(
                    "ASSISTANT_LLM_API_KEY is required when assistant.llm.provider=openai"
                            + " (or set ASSISTANT_LLM_PROVIDER=none to run without an LLM)");
        }
        OpenAiChatOptions options = OpenAiChatOptions.builder()
                .baseUrl(llm.baseUrl())
                .apiKey(llm.apiKey())
                .model(llm.model())
                .build();
        OpenAiChatModel chatModel = OpenAiChatModel.builder().options(options).build();
        return new SpringAiChatModelAdapter(ChatClient.builder(chatModel).build());
    }

    @Bean
    ConversationMemoryPort conversationMemoryPort(AssistantMemoryProperties memory) {
        return new InMemoryConversationMemoryAdapter(memory.maxTurnsPerConversation(), memory.maxConversations());
    }

    /** Stub until RAG over pgvector (FTW-80). */
    @Bean
    LoadFleetContextPort loadFleetContextPort() {
        return new StubFleetContextAdapter();
    }

    @Bean
    AskAssistantUseCase askAssistantUseCase(
            ChatModelPort chatModel,
            LoadFleetContextPort fleetContext,
            ConversationMemoryPort memory) {
        return new AskAssistantUseCase(chatModel, fleetContext, memory);
    }
}
