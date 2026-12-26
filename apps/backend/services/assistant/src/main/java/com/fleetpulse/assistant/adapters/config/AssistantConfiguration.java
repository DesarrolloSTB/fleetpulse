package com.fleetpulse.assistant.adapters.config;

import com.fleetpulse.assistant.adapters.out.embedding.SpringAiEmbeddingAdapter;
import com.fleetpulse.assistant.adapters.out.embedding.UnavailableEmbeddingAdapter;
import com.fleetpulse.assistant.adapters.out.llm.SpringAiChatModelAdapter;
import com.fleetpulse.assistant.adapters.out.memory.InMemoryConversationMemoryAdapter;
import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ChatModelUnavailableException;
import com.fleetpulse.assistant.application.port.out.ConversationMemoryPort;
import com.fleetpulse.assistant.application.port.out.EmbeddingPort;
import com.fleetpulse.assistant.application.port.out.FleetReadPort;
import com.fleetpulse.assistant.application.port.out.KnowledgePort;
import com.fleetpulse.assistant.application.usecase.AskAssistantUseCase;
import com.fleetpulse.assistant.application.usecase.DailyReportText;
import com.fleetpulse.assistant.application.usecase.FleetMcpToolsUseCase;
import com.fleetpulse.assistant.application.usecase.IndexKnowledgeUseCase;
import com.fleetpulse.assistant.application.usecase.SearchKnowledgeUseCase;
import io.modelcontextprotocol.server.transport.DefaultServerTransportSecurityValidator;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.mcp.customizer.McpServerCustomizer;
import org.springframework.ai.mcp.server.webmvc.transport.WebMvcStatelessServerTransport;
import org.springframework.ai.openai.OpenAiChatModel;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.OpenAiEmbeddingModel;
import org.springframework.ai.openai.OpenAiEmbeddingOptions;
import org.springframework.beans.factory.annotation.Value;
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
@EnableConfigurationProperties({
    AssistantLlmProperties.class,
    AssistantMemoryProperties.class,
    AssistantEmbeddingProperties.class,
    AssistantRagProperties.class
})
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
    DailyReportText dailyReportText(ChatModelPort model) {
        return new DailyReportText(model);
    }

    @Bean
    EmbeddingPort embeddingPort(AssistantEmbeddingProperties embedding) {
        if (!embedding.configured()) {
            return new UnavailableEmbeddingAdapter();
        }
        if (embedding.dimensions() != 1536) {
            throw new IllegalStateException("ASSISTANT_EMBEDDING_DIMENSIONS must be 1536");
        }
        OpenAiEmbeddingOptions options = OpenAiEmbeddingOptions.builder()
                .baseUrl(embedding.baseUrl())
                .apiKey(embedding.apiKey())
                .model(embedding.model())
                .dimensions(embedding.dimensions())
                .build();
        return new SpringAiEmbeddingAdapter(OpenAiEmbeddingModel.builder().options(options).build());
    }

    @Bean
    ConversationMemoryPort conversationMemoryPort(AssistantMemoryProperties memory) {
        return new InMemoryConversationMemoryAdapter(memory.maxTurnsPerConversation(), memory.maxConversations());
    }

    @Bean
    AskAssistantUseCase askAssistantUseCase(
            ChatModelPort chatModel,
            ConversationMemoryPort memory,
            EmbeddingPort embeddings,
            SearchKnowledgeUseCase searchKnowledge) {
        return new AskAssistantUseCase(chatModel, memory, embeddings, searchKnowledge);
    }

    @Bean
    SearchKnowledgeUseCase searchKnowledgeUseCase(
            EmbeddingPort embeddings, KnowledgePort knowledge, AssistantRagProperties rag) {
        return new SearchKnowledgeUseCase(
                embeddings, knowledge, rag.minimumScore(), rag.defaultLimit());
    }

    @Bean
    IndexKnowledgeUseCase indexKnowledgeUseCase(EmbeddingPort embeddings, KnowledgePort knowledge) {
        return new IndexKnowledgeUseCase(embeddings, knowledge);
    }

    @Bean
    FleetMcpToolsUseCase fleetMcpToolsUseCase(FleetReadPort fleetReadPort) {
        return new FleetMcpToolsUseCase(fleetReadPort);
    }

    @Bean
    McpServerCustomizer<WebMvcStatelessServerTransport.Builder> mcpOriginSecurityCustomizer(
            @Value("${fleetpulse.cors.allowed-origins:http://localhost:5173}") List<String> allowedOrigins) {
        List<String> normalized = allowedOrigins.stream()
                .map(String::trim)
                .filter(origin -> !origin.isEmpty())
                .toList();
        return builder -> builder.securityValidator(
                DefaultServerTransportSecurityValidator.builder()
                        .allowedOrigins(normalized)
                        .build());
    }
}
