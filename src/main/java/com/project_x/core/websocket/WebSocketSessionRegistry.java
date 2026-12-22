package com.project_x.core.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.WebSocketHandlerDecorator;

import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks open WebSocket sessions and closes any whose access token has
 * expired, so a leaked token cannot keep a socket open indefinitely. The
 * client then refreshes its token and reconnects.
 */
@Component
public class WebSocketSessionRegistry {

    /** Application close code: the client should refresh its token and reconnect. */
    public static final CloseStatus TOKEN_EXPIRED = new CloseStatus(4401, "Access token expired");

    private static final Logger log = LoggerFactory.getLogger(WebSocketSessionRegistry.class);

    private final Map<String, TrackedSession> sessions = new ConcurrentHashMap<>();
    private final Clock clock;

    public WebSocketSessionRegistry() {
        this(Clock.systemUTC());
    }

    WebSocketSessionRegistry(Clock clock) {
        this.clock = clock;
    }

    /** Wraps the STOMP handler so every session is registered and removed. */
    public WebSocketHandler decorate(WebSocketHandler handler) {
        return new WebSocketHandlerDecorator(handler) {
            @Override
            public void afterConnectionEstablished(WebSocketSession session) throws Exception {
                sessions.put(session.getId(), new TrackedSession(session, null));
                super.afterConnectionEstablished(session);
            }

            @Override
            public void afterConnectionClosed(WebSocketSession session, CloseStatus closeStatus) throws Exception {
                sessions.remove(session.getId());
                super.afterConnectionClosed(session, closeStatus);
            }
        };
    }

    /** Records when the token used on CONNECT expires. */
    public void markAuthenticated(String sessionId, Instant tokenExpiresAt) {
        sessions.computeIfPresent(sessionId, (id, tracked) -> new TrackedSession(tracked.session(), tokenExpiresAt));
    }

    @Scheduled(fixedDelayString = "${app.websocket.expiry-check-ms:30000}")
    public void closeExpiredSessions() {
        Instant now = clock.instant();
        sessions.values().stream()
                .filter(tracked -> tracked.expiresAt() != null && !now.isBefore(tracked.expiresAt()))
                .forEach(tracked -> close(tracked.session()));
    }

    int openSessionCount() {
        return sessions.size();
    }

    private void close(WebSocketSession session) {
        sessions.remove(session.getId());
        try {
            session.close(TOKEN_EXPIRED);
        } catch (IOException exception) {
            log.debug("Could not close expired WebSocket session {}: {}", session.getId(), exception.getMessage());
        }
    }

    private record TrackedSession(WebSocketSession session, Instant expiresAt) {
    }
}
