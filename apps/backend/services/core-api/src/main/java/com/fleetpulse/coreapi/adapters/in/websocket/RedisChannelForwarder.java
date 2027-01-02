package com.fleetpulse.coreapi.adapters.in.websocket;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.SimpMessageSendingOperations;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Forwards every message of the Redis pub/sub channels (Confluence 5.3) to the STOMP topic with
 * the same name (4.7): {@code vehicle.42.position} goes to {@code /topic/vehicle.42.position}.
 * The JSON is sent as it arrives; its format belongs to the producer.
 */
@Component
class RedisChannelForwarder implements MessageListener {

    /** The five channels of 5.3, as Redis patterns. */
    static final List<String> CHANNEL_PATTERNS = List.of(
            "account.*.positions",
            "vehicle.*.position",
            "account.*.alerts",
            "vehicle.*.commands",
            "account.*.engine-requests");

    private static final Logger log = LoggerFactory.getLogger(RedisChannelForwarder.class);
    private static final JsonMapper JSON = new JsonMapper();

    private final SimpMessageSendingOperations stomp;

    RedisChannelForwarder(SimpMessageSendingOperations stomp) {
        this.stomp = stomp;
    }

    @Override
    public void onMessage(Message message, byte[] pattern) {
        String channel = new String(message.getChannel(), StandardCharsets.UTF_8);
        try {
            stomp.send("/topic/" + channel, MessageBuilder.withPayload(message.getBody())
                    .setHeader(MessageHeaders.CONTENT_TYPE, MimeTypeUtils.APPLICATION_JSON)
                    .build());
            if (channel.startsWith("account.") && channel.endsWith(".alerts")) {
                forwardToVehicle(message.getBody());
            }
        } catch (MessagingException e) {
            log.warn("Could not forward Redis channel {} to WebSocket", channel, e);
        }
    }

    /** Only the owners of the vehicle can listen to its topic. A failed send reaches the caller, which logs it. */
    private void forwardToVehicle(byte[] body) {
        JsonNode tree;
        try {
            tree = JSON.readTree(body);
        } catch (JacksonException notJson) {
            return; // The account topic already received it.
        }
        if (tree.hasNonNull("vehicleId")) {
            stomp.send("/topic/vehicle." + tree.get("vehicleId").asString() + ".alerts",
                    MessageBuilder.withPayload(body)
                            .setHeader(MessageHeaders.CONTENT_TYPE, MimeTypeUtils.APPLICATION_JSON)
                            .build());
        }
    }
}
