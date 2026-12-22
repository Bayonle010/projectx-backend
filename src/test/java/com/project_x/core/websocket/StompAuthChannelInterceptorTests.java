package com.project_x.core.websocket;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.security.AccessTokenValidator;
import com.project_x.core.security.AccessTokenValidator.ValidatedAccessToken;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.user.entity.User;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class StompAuthChannelInterceptorTests {

    private final AccessTokenValidator validator = mock(AccessTokenValidator.class);
    private final WebSocketSessionRegistry registry = mock(WebSocketSessionRegistry.class);
    private final StompAuthChannelInterceptor interceptor = new StompAuthChannelInterceptor(validator, registry);

    private final User user = User.builder().id(UUID.randomUUID()).build();

    @Test
    void connectWithAccessTokenSetsUserAndRecordsExpiry() {
        Instant expiresAt = Instant.now().plusSeconds(3600);
        when(validator.validate("good-token")).thenReturn(
                new ValidatedAccessToken(user, AuthenticationIdentity.builder().id(user.getId().toString()).build(), expiresAt));
        StompHeaderAccessor accessor = accessor(StompCommand.CONNECT, null);
        accessor.setNativeHeader("Authorization", "Bearer good-token");

        Message<?> result = interceptor.preSend(message(accessor), null);

        StompHeaderAccessor resultAccessor = StompHeaderAccessor.wrap(result);
        assertThat(resultAccessor.getUser()).isInstanceOf(StompPrincipal.class);
        assertThat(resultAccessor.getUser().getName()).isEqualTo(user.getId().toString());
        verify(registry).markAuthenticated("session-1", expiresAt);
    }

    @Test
    void connectWithoutTokenIsRejected() {
        assertThatThrownBy(() -> interceptor.preSend(message(accessor(StompCommand.CONNECT, null)), null))
                .isInstanceOf(MessageDeliveryException.class);
        verify(validator, never()).validate(anyString());
    }

    @Test
    void connectWithRefreshOrExpiredTokenIsRejected() {
        when(validator.validate("refresh-token")).thenThrow(new InvalidCredentialException("Token is not an access token"));
        StompHeaderAccessor accessor = accessor(StompCommand.CONNECT, null);
        accessor.setNativeHeader("Authorization", "Bearer refresh-token");

        assertThatThrownBy(() -> interceptor.preSend(message(accessor), null))
                .isInstanceOf(MessageDeliveryException.class);
        verify(registry, never()).markAuthenticated(anyString(), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void subscribeToOwnQueueIsAllowed() {
        StompHeaderAccessor accessor = authenticated(StompCommand.SUBSCRIBE, "/user/queue/messages", Instant.now().plusSeconds(60));

        assertThat(interceptor.preSend(message(accessor), null)).isNotNull();
    }

    @Test
    void subscribeOutsideUserQueuesIsRejected() {
        StompHeaderAccessor broadcast = authenticated(StompCommand.SUBSCRIBE, "/queue/messages", Instant.now().plusSeconds(60));
        StompHeaderAccessor otherUser = authenticated(StompCommand.SUBSCRIBE, "/user/someone-else/queue/messages", Instant.now().plusSeconds(60));

        assertThatThrownBy(() -> interceptor.preSend(message(broadcast), null)).isInstanceOf(MessageDeliveryException.class);
        assertThatThrownBy(() -> interceptor.preSend(message(otherUser), null)).isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void sendOnlyToApplicationDestinations() {
        StompHeaderAccessor toApp = authenticated(StompCommand.SEND, "/app/typing", Instant.now().plusSeconds(60));
        StompHeaderAccessor toBroker = authenticated(StompCommand.SEND, "/user/queue/messages", Instant.now().plusSeconds(60));

        assertThat(interceptor.preSend(message(toApp), null)).isNotNull();
        assertThatThrownBy(() -> interceptor.preSend(message(toBroker), null)).isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void framesAfterTokenExpiryAreRejected() {
        StompHeaderAccessor accessor = authenticated(StompCommand.SEND, "/app/typing", Instant.now().minusSeconds(1));

        assertThatThrownBy(() -> interceptor.preSend(message(accessor), null))
                .isInstanceOf(MessageDeliveryException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void framesWithoutConnectAreRejected() {
        StompHeaderAccessor accessor = accessor(StompCommand.SUBSCRIBE, "/user/queue/messages");

        assertThatThrownBy(() -> interceptor.preSend(message(accessor), null)).isInstanceOf(MessageDeliveryException.class);
    }

    @Test
    void disconnectIsAlwaysAllowed() {
        assertThat(interceptor.preSend(message(accessor(StompCommand.DISCONNECT, null)), null)).isNotNull();
    }

    private StompHeaderAccessor authenticated(StompCommand command, String destination, Instant expiresAt) {
        StompHeaderAccessor accessor = accessor(command, destination);
        accessor.setUser(new StompPrincipal(AuthenticationIdentity.builder().id(user.getId().toString()).build(), expiresAt));
        return accessor;
    }

    private static StompHeaderAccessor accessor(StompCommand command, String destination) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        accessor.setSessionId("session-1");
        if (destination != null) {
            accessor.setDestination(destination);
        }
        accessor.setLeaveMutable(true);
        return accessor;
    }

    private static Message<byte[]> message(StompHeaderAccessor accessor) {
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }
}
