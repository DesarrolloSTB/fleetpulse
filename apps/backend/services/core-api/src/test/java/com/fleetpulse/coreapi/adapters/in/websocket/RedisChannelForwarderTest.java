package com.fleetpulse.coreapi.adapters.in.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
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

    @Test
    void forwardsAccountAlertToVehicleOwnerTopicWhenOwnerIdIsPresent() {
        byte[] json = "{\"id\":\"1\",\"vehicleId\":\"v-1\",\"ownerId\":\"o-1\",\"type\":\"SOS\"}"
                .getBytes(StandardCharsets.UTF_8);

        forwarder.onMessage(new DefaultMessage(bytes("account.a-1.alerts"), json), bytes("account.*.alerts"));

        verify(stomp).send(eq("/topic/account.a-1.alerts"), org.mockito.ArgumentMatchers.<Message<byte[]>>any());
        verify(stomp).send(eq("/topic/vehicle.v-1.alerts"), org.mockito.ArgumentMatchers.<Message<byte[]>>any());
    }

    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void aFailedOwnerAlertIsLogged(CapturedOutput output) {
        byte[] json = "{\"vehicleId\":\"v-1\",\"ownerId\":\"o-1\"}".getBytes(StandardCharsets.UTF_8);
        doThrow(new MessageDeliveryException("broker down")).when(stomp)
                .send(eq("/topic/vehicle.v-1.alerts"), org.mockito.ArgumentMatchers.<Message<byte[]>>any());

        forwarder.onMessage(new DefaultMessage(bytes("account.a-1.alerts"), json), bytes("account.*.alerts"));

        assertThat(output).contains("Could not forward Redis channel account.a-1.alerts");
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }
}
