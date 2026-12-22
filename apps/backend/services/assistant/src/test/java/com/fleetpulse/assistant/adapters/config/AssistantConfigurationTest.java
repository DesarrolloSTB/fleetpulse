package com.fleetpulse.assistant.adapters.config;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fleetpulse.assistant.adapters.out.embedding.SpringAiEmbeddingAdapter;
import com.fleetpulse.assistant.adapters.out.llm.SpringAiChatModelAdapter;
import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ChatModelUnavailableException;
import java.util.List;
import org.junit.jupiter.api.Test;

class AssistantConfigurationTest {

    private final AssistantConfiguration config = new AssistantConfiguration();

    @Test
    void returnsUnavailablePortWhenProviderIsNone() {
        ChatModelPort port = config.chatModelPort(
                new AssistantLlmProperties("none", "https://api.openai.com/v1", "", "gpt-4o-mini"));

        assertThrows(ChatModelUnavailableException.class, () -> port.complete(List.of()));
    }

    @Test
    void rejectsOpenAiProviderWithoutApiKey() {
        AssistantLlmProperties props =
                new AssistantLlmProperties("openai", "https://api.openai.com/v1", "  ", "gpt-4o-mini");

        assertThrows(IllegalStateException.class, () -> config.chatModelPort(props));
    }

    @Test
    void buildsSpringAiAdapterWhenOpenAiProviderHasApiKey() {
        AssistantLlmProperties props =
                new AssistantLlmProperties("openai", "https://api.openai.com/v1", "sk-test", "gpt-4o-mini");

        ChatModelPort port = config.chatModelPort(props);

        assertInstanceOf(SpringAiChatModelAdapter.class, port);
    }

    @Test
    void turnsTheDocumentSearchOffWithoutAProviderOrAKey() {
        assertFalse(config.embeddingPort(embedding("none", "sk-test", 1536)).isAvailable());
        assertFalse(config.embeddingPort(embedding("openai", null, 1536)).isAvailable());
        assertFalse(config.embeddingPort(embedding("openai", " ", 1536)).isAvailable());
    }

    @Test
    void acceptsOnlyTheVectorSizeOfTheTable() {
        assertInstanceOf(SpringAiEmbeddingAdapter.class, config.embeddingPort(embedding("openai", "sk-test", 1536)));

        AssistantEmbeddingProperties small = embedding("openai", "sk-test", 768);
        assertThrows(IllegalStateException.class, () -> config.embeddingPort(small));
    }

    private static AssistantEmbeddingProperties embedding(String provider, String key, int dimensions) {
        return new AssistantEmbeddingProperties(
                provider, "https://api.openai.com/v1", key, "text-embedding-3-small", dimensions);
    }
}
