package com.fleetpulse.coreapi.adapters.in.websocket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fleetpulse.coreapi.application.usecase.AuthorizeChannelSubscriptionUseCase;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

/** FTW-60 criteria 2 to 4: CONNECT needs a valid token, SUBSCRIBE follows the channel rules. */
class StompAuthInterceptorTest {

    private final JwtDecoder decoder = mock(JwtDecoder.class);
    private final AuthorizeChannelSubscriptionUseCase subscriptions = mock(AuthorizeChannelSubscriptionUseCase.class);
    private final StompAuthInterceptor interceptor =
            new StompAuthInterceptor(decoder, new JwtAuthenticationConverter(), subscriptions);
    private final MessageChannel channel = mock(MessageChannel.class);

    @Test
    void validTokenSetsTheUserOfTheSession() {
        when(decoder.decode("good")).thenReturn(Jwt.withTokenValue("good")
                .header("alg", "RS256").subject("user-1").issuedAt(Instant.now()).build());
        Message<byte[]> connect = connect("Bearer good");

        interceptor.preSend(connect, channel);

        assertThat(StompHeaderAccessor.wrap(connect).getUser().getName()).isEqualTo("user-1");
    }

    @Test
    void connectWithoutTokenIsRejected() {
        assertThatThrownBy(() -> interceptor.preSend(connect(null), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void connectWithInvalidTokenIsRejected() {
        when(decoder.decode("bad")).thenThrow(new BadJwtException("expired"));

        assertThatThrownBy(() -> interceptor.preSend(connect("Bearer bad"), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void allowedSubscriptionPasses() {
        when(subscriptions.canSubscribe("user-1", "vehicle.42.position")).thenReturn(true);
        Message<byte[]> subscribe = frame(StompCommand.SUBSCRIBE, "/topic/vehicle.42.position");

        assertThat(interceptor.preSend(subscribe, channel)).isSameAs(subscribe);
    }

    @Test
    void foreignSubscriptionIsRejected() {
        when(subscriptions.canSubscribe("user-1", "vehicle.99.position")).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/topic/vehicle.99.position"), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void destinationOutsideTopicIsRejected() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, "/queue/anything"), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void clientsCannotSend() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SEND, "/topic/vehicle.42.position"), channel))
                .isInstanceOf(MessageDeliveryException.class);
    }

    private static Message<byte[]> frame(StompCommand command, String destination) {
        StompHeaderAccessor stomp = StompHeaderAccessor.create(command);
        stomp.setDestination(destination);
        stomp.setUser(new TestingAuthenticationToken("user-1", null));
        return MessageBuilder.createMessage(new byte[0], stomp.getMessageHeaders());
    }

    private static Message<byte[]> connect(String authorization) {
        StompHeaderAccessor stomp = StompHeaderAccessor.create(StompCommand.CONNECT);
        if (authorization != null) {
            stomp.setNativeHeader("Authorization", authorization);
        }
        stomp.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], stomp.getMessageHeaders());
    }
}
