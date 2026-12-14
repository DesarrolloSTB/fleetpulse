package com.fleetpulse.assistant.adapters.config;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;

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
}
