package com.fleetpulse.coreapi.adapters.in.websocket;

import com.fleetpulse.coreapi.application.usecase.AuthorizeChannelSubscriptionUseCase;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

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

    private static final long HEARTBEAT_MILLIS = 10_000;

    private final String[] allowedOrigins;
    private final StompAuthInterceptor authInterceptor;

    /** Same browser origins as CORS ({@code CORS_ALLOWED_ORIGINS}) and the same JWT rules as REST. */
    WebSocketConfig(@Value("${fleetpulse.cors.allowed-origins}") String[] allowedOrigins,
                    JwtDecoder jwtDecoder, JwtAuthenticationConverter jwtConverter,
                    AuthorizeChannelSubscriptionUseCase subscriptions) {
        this.allowedOrigins = allowedOrigins;
        this.authInterceptor = new StompAuthInterceptor(jwtDecoder, jwtConverter, subscriptions);
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws").setAllowedOrigins(allowedOrigins);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        ThreadPoolTaskScheduler heartbeat = new ThreadPoolTaskScheduler();
        heartbeat.setThreadNamePrefix("ws-heartbeat-");
        heartbeat.initialize();
        registry.enableSimpleBroker("/topic")
                .setHeartbeatValue(new long[] {HEARTBEAT_MILLIS, HEARTBEAT_MILLIS})
                .setTaskScheduler(heartbeat);
    }
}
