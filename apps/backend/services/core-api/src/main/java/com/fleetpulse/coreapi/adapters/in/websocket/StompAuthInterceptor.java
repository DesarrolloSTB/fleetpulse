package com.fleetpulse.coreapi.adapters.in.websocket;

import com.fleetpulse.coreapi.application.usecase.AuthorizeChannelSubscriptionUseCase;
import java.security.Principal;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

/**
 * Checks the Keycloak token on the STOMP CONNECT (Confluence 4.7). A browser cannot send an
 * {@code Authorization} header in the WebSocket handshake, so the app sends it in the CONNECT
 * frame. A missing or invalid token gets an ERROR frame and the connection is closed.
 *
 * <p>Then every SUBSCRIBE is checked against the channel rules, and clients may not SEND: only
 * the server publishes on {@code /topic}.
 */
class StompAuthInterceptor implements ChannelInterceptor {

    private static final Logger log = LoggerFactory.getLogger(StompAuthInterceptor.class);
    private static final String BEARER = "Bearer ";
    private static final String TOPIC = "/topic/";

    private final JwtDecoder jwtDecoder;
    private final JwtAuthenticationConverter jwtConverter;
    private final AuthorizeChannelSubscriptionUseCase subscriptions;
    private final TaskScheduler scheduler;
    private final Consumer<String> closeSession;
    private final ConcurrentHashMap<String, ScheduledFuture<?>> expirations = new ConcurrentHashMap<>();

    StompAuthInterceptor(JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtConverter,
                         AuthorizeChannelSubscriptionUseCase subscriptions) {
        this(jwtDecoder, jwtConverter, subscriptions, null, id -> { });
    }

    StompAuthInterceptor(JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtConverter,
                         AuthorizeChannelSubscriptionUseCase subscriptions,
                         TaskScheduler scheduler, Consumer<String> closeSession) {
        this.jwtDecoder = jwtDecoder;
        this.jwtConverter = jwtConverter;
        this.subscriptions = subscriptions;
        this.scheduler = scheduler;
        this.closeSession = closeSession;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor stomp = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (stomp == null || stomp.getCommand() == null) {
            return message;
        }
        switch (stomp.getCommand()) {
            case CONNECT -> {
                Jwt jwt = decode(stomp.getFirstNativeHeader("Authorization"));
                Authentication user = jwtConverter.convert(jwt);
                stomp.setUser(user);
                scheduleExpiration(stomp.getSessionId(), jwt.getExpiresAt());
                log.info("WebSocket connect user={}", user.getName());
            }
            case SUBSCRIBE -> authorize(stomp.getUser(), stomp.getDestination());
            case SEND -> throw new MessageDeliveryException("Clients cannot send messages");
            case DISCONNECT -> {
                cancelExpiration(stomp.getSessionId());
                log.info("WebSocket disconnect user={}", name(stomp.getUser()));
            }
            default -> { }
        }
        return message;
    }

    void cancelExpiration(String sessionId) {
        if (sessionId == null) {
            return;
        }
        ScheduledFuture<?> future = expirations.remove(sessionId);
        if (future != null) {
            future.cancel(false);
        }
    }

    private void scheduleExpiration(String sessionId, Instant expiresAt) {
        if (scheduler == null || sessionId == null || expiresAt == null) {
            return;
        }
        cancelExpiration(sessionId);
        expirations.put(sessionId, scheduler.schedule(() -> {
            expirations.remove(sessionId);
            closeSession.accept(sessionId);
        }, expiresAt));
    }

    private void authorize(Principal user, String destination) {
        boolean allowed = user != null && destination != null && destination.startsWith(TOPIC)
                && subscriptions.canSubscribe(user.getName(), destination.substring(TOPIC.length()));
        if (!allowed) {
            log.info("WebSocket subscription rejected user={} destination={}", name(user), destination);
            throw new MessageDeliveryException("Subscription not allowed: " + destination);
        }
    }

    private static String name(Principal user) {
        return user == null ? "anonymous" : user.getName();
    }

    private Jwt decode(String header) {
        if (header == null || !header.startsWith(BEARER)) {
            throw new MessageDeliveryException("Missing bearer token on CONNECT");
        }
        try {
            return jwtDecoder.decode(header.substring(BEARER.length()));
        } catch (JwtException e) {
            throw new MessageDeliveryException("Invalid token on CONNECT");
        }
    }
}
