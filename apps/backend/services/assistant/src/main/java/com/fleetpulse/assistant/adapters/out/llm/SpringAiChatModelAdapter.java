package com.fleetpulse.assistant.adapters.out.llm;

import com.fleetpulse.assistant.application.port.out.ChatModelPort;
import com.fleetpulse.assistant.application.port.out.ChatModelUnavailableException;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import java.util.List;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * FTW-78: {@link ChatModelPort} over a Spring AI {@link ChatClient}. The client is built in
 * {@code adapters.config} from an OpenAI-compatible {@code OpenAiChatModel}, so any
 * OpenAI-compatible endpoint works (ASSISTANT_LLM_BASE_URL).
 */
public class SpringAiChatModelAdapter implements ChatModelPort {

    private final ChatClient chatClient;

    public SpringAiChatModelAdapter(ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    @Override
    public String complete(List<ChatMessage> messages) {
        List<Message> prompt = messages.stream()
                .map(SpringAiChatModelAdapter::toSpringAiMessage)
                .toList();
        try {
            String content = chatClient.prompt().messages(prompt).call().content();
            return content == null ? "" : content;
        } catch (RuntimeException providerError) {
            // 429, 5xx or a timeout of the provider: the client gets a 503, the cause stays in the log.
            throw new ChatModelUnavailableException(providerError);
        }
    }

    private static Message toSpringAiMessage(ChatMessage message) {
        return switch (message.role()) {
            case SYSTEM -> new SystemMessage(message.text());
            case USER -> new UserMessage(message.text());
            case ASSISTANT -> new AssistantMessage(message.text());
        };
    }
}
