package com.fleetpulse.coreapi.adapters.in.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.util.MimeTypeUtils;

/** FTW-60: a Redis message reaches the STOMP topic with the same name and the same JSON. */
class RedisChannelForwarderTest {

    private final SimpMessageSendingOperations stomp = mock(SimpMessageSendingOperations.class);
    private final RedisChannelForwarder forwarder = new RedisChannelForwarder(stomp);

    @Test
    @SuppressWarnings("unchecked")
    void forwardsTheMessageUnchangedToTheTopicWithTheSameName() {
        byte[] json = "{\"type\":\"position\",\"lat\":-0.22}".getBytes(StandardCharsets.UTF_8);

        forwarder.onMessage(new DefaultMessage(bytes("vehicle.42.position"), json), bytes("vehicle.*.position"));

        ArgumentCaptor<Message<byte[]>> sent = ArgumentCaptor.forClass(Message.class);
        verify(stomp).send(eq("/topic/vehicle.42.position"), sent.capture());
        assertThat(sent.getValue().getPayload()).isEqualTo(json);
        assertThat(sent.getValue().getHeaders().get(MessageHeaders.CONTENT_TYPE))
                .isEqualTo(MimeTypeUtils.APPLICATION_JSON);
    }

    @Test
    void listensToTheFiveChannelsOfConfluence53() {
        assertThat(RedisChannelForwarder.CHANNEL_PATTERNS).containsExactly(
                "account.*.positions", "vehicle.*.position", "account.*.alerts",
                "vehicle.*.commands", "account.*.engine-requests");
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
