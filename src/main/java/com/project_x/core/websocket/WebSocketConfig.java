package com.project_x.core.websocket;

import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.StompWebSocketEndpointRegistration;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

import java.util.Arrays;

/**
 * STOMP over WebSocket at {@code /ws}. Clients connect with
 * {@code wss://<host>/ws}, send the access token in the CONNECT frame and
 * subscribe to {@code /user/queue/...}.
 *
 * <p>Uses the in-memory broker, which is enough for one app instance. With
 * more instances, switch to a broker relay on RabbitMQ's STOMP plugin.</p>
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    /** Server and client heartbeats keep idle sockets open through nginx and detect dead clients. */
    static final long HEARTBEAT_MILLISECONDS = 25_000;

    private final StompAuthChannelInterceptor authChannelInterceptor;
    private final WebSocketSessionRegistry sessionRegistry;

    @Value("${app.cors.allowed-origins:*}")
    private String allowedOrigins;

    // Not a bean on purpose: a TaskScheduler bean would take over @Scheduled jobs app-wide.
    private final ThreadPoolTaskScheduler heartbeatScheduler = createHeartbeatScheduler();

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        StompWebSocketEndpointRegistration endpoint = registry.addEndpoint("/ws");
        String raw = allowedOrigins == null ? "*" : allowedOrigins.trim();
        if (raw.isEmpty() || "*".equals(raw)) {
            endpoint.setAllowedOriginPatterns("*");
        } else {
            endpoint.setAllowedOrigins(Arrays.stream(raw.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isBlank())
                    .toArray(String[]::new));
        }
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/queue")
                .setHeartbeatValue(new long[]{HEARTBEAT_MILLISECONDS, HEARTBEAT_MILLISECONDS})
                .setTaskScheduler(heartbeatScheduler);
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authChannelInterceptor);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.addDecoratorFactory(sessionRegistry::decorate);
    }

    @PreDestroy
    void shutdownHeartbeatScheduler() {
        heartbeatScheduler.shutdown();
    }

    private static ThreadPoolTaskScheduler createHeartbeatScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("ws-heartbeat-");
        scheduler.initialize();
        return scheduler;
    }
}
