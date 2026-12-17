package com.fleetpulse.assistant.adapters.out.llm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fleetpulse.assistant.application.port.out.ChatModelUnavailableException;
import com.fleetpulse.assistant.domain.assistant.ChatMessage;
import com.fleetpulse.assistant.domain.assistant.ChatMessage.Role;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

/** FTW-78: the adapter sends the conversation in order and turns provider errors into a 503 cause. */
class SpringAiChatModelAdapterTest {

    private final AtomicReference<Prompt> sent = new AtomicReference<>();

    private SpringAiChatModelAdapter adapterAnswering(String answer) {
        ChatModel model = prompt -> {
            sent.set(prompt);
            return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
        };
        return new SpringAiChatModelAdapter(ChatClient.create(model));
    }

    @Test
    void sendsEveryMessageWithItsRoleAndReturnsTheAnswer() {
        String answer = adapterAnswering("Two trucks").complete(List.of(
                new ChatMessage(Role.SYSTEM, "rules"),
                new ChatMessage(Role.USER, "How many trucks?"),
                new ChatMessage(Role.ASSISTANT, "Let me check"),
                new ChatMessage(Role.USER, "And now?")));

        assertThat(answer).isEqualTo("Two trucks");
        assertThat(sent.get().getInstructions())
                .extracting(Message::getMessageType, Message::getText)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(MessageType.SYSTEM, "rules"),
                        org.assertj.core.groups.Tuple.tuple(MessageType.USER, "How many trucks?"),
                        org.assertj.core.groups.Tuple.tuple(MessageType.ASSISTANT, "Let me check"),
                        org.assertj.core.groups.Tuple.tuple(MessageType.USER, "And now?"));
    }

    @Test
    void anEmptyAnswerBecomesAnEmptyString() {
        assertThat(adapterAnswering(null).complete(List.of(new ChatMessage(Role.USER, "hi")))).isEmpty();
    }

    @Test
    void aProviderErrorBecomesChatModelUnavailable() {
        ChatModel failing = prompt -> {
            throw new IllegalStateException("429 Too Many Requests");
        };
        SpringAiChatModelAdapter adapter = new SpringAiChatModelAdapter(ChatClient.create(failing));

        assertThatThrownBy(() -> adapter.complete(List.of(new ChatMessage(Role.USER, "hi"))))
                .isInstanceOf(ChatModelUnavailableException.class)
                .hasCauseInstanceOf(IllegalStateException.class);
    }
}
