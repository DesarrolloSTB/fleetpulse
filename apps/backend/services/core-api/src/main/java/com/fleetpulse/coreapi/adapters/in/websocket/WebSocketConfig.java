package com.fleetpulse.coreapi.adapters.in.websocket;

import com.fleetpulse.coreapi.application.usecase.AuthorizeChannelSubscriptionUseCase;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

/**
 * STOMP over WebSocket (FTW-60, Confluence 4.7): the apps connect to {@code /ws} and subscribe
 * to {@code /topic/{channel}}, where the channel has the same name as the Redis channel of 5.3.
 *
 * <p>The simple in-memory broker is enough: Redis pub/sub already sends every message to all
 * core-api replicas. The heartbeat keeps idle connections open behind the ALB.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private static final Logger log = LoggerFactory.getLogger(WebSocketConfig.class);
    private static final long HEARTBEAT_MILLIS = 10_000;

    private final String[] allowedOrigins;
    private final ThreadPoolTaskScheduler scheduler;
    private final ConcurrentHashMap<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final StompAuthInterceptor authInterceptor;

    /** Same browser origins as CORS ({@code CORS_ALLOWED_ORIGINS}) and the same JWT rules as REST. */
    WebSocketConfig(@Value("${fleetpulse.cors.allowed-origins}") String[] allowedOrigins,
                    JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtConverter,
                    AuthorizeChannelSubscriptionUseCase subscriptions) {
        this.allowedOrigins = allowedOrigins;
        this.scheduler = new ThreadPoolTaskScheduler();
        this.scheduler.setThreadNamePrefix("ws-heartbeat-");
        this.scheduler.initialize();
        this.authInterceptor = new StompAuthInterceptor(
                jwtDecoder, jwtConverter, subscriptions, scheduler, this::closeExpiredSession);
    }

    @PreDestroy
    void shutdownScheduler() {
        scheduler.shutdown();
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(allowedOrigins);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registry) {
        registry.addDecoratorFactory(handler -> new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                sessions.put(session.getId(), session);
                super.afterConnectionEstablished(session);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) throws Exception {
                sessions.remove(session.getId());
                authInterceptor.cancelExpiration(session.getId());
                super.afterConnectionClosed(session, closeStatus);
            }
        });
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic")
                .setHeartbeatValue(new long[] {HEARTBEAT_MILLIS, HEARTBEAT_MILLIS})
                .setTaskScheduler(scheduler);
    }

    private void closeExpiredSession(String sessionId) {
        WebSocketSession session = sessions.remove(sessionId);
        if (session != null && session.isOpen()) {
            try {
                session.close(CloseStatus.POLICY_VIOLATION);
            } catch (IOException e) {
                log.debug("Failed to close expired WebSocket session={}", sessionId, e);
            }
        }
    }
}
