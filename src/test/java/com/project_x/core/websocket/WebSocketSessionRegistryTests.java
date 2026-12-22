package com.project_x.core.websocket;

import org.junit.jupiter.api.Test;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.WebSocketSession;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebSocketSessionRegistryTests {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");

    private final WebSocketSessionRegistry registry =
            new WebSocketSessionRegistry(Clock.fixed(NOW, ZoneOffset.UTC));
    private final WebSocketHandler decorated = registry.decorate(mock(WebSocketHandler.class));

    @Test
    void closesOnlySessionsWhoseTokenExpired() throws Exception {
        WebSocketSession expired = session("expired");
        WebSocketSession active = session("active");
        WebSocketSession notYetConnected = session("pending");
        decorated.afterConnectionEstablished(expired);
        decorated.afterConnectionEstablished(active);
        decorated.afterConnectionEstablished(notYetConnected);
        registry.markAuthenticated("expired", NOW.minusSeconds(1));
        registry.markAuthenticated("active", NOW.plusSeconds(600));

        registry.closeExpiredSessions();

        verify(expired).close(WebSocketSessionRegistry.TOKEN_EXPIRED);
        verify(active, never()).close(WebSocketSessionRegistry.TOKEN_EXPIRED);
        verify(notYetConnected, never()).close(WebSocketSessionRegistry.TOKEN_EXPIRED);
        assertThat(registry.openSessionCount()).isEqualTo(2);
    }

    @Test
    void forgetsClosedSessions() throws Exception {
        WebSocketSession session = session("s1");
        decorated.afterConnectionEstablished(session);

        decorated.afterConnectionClosed(session, CloseStatus.NORMAL);

        assertThat(registry.openSessionCount()).isZero();
    }

    private static WebSocketSession session(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        return session;
    }
}
