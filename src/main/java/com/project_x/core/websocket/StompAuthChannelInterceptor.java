package com.project_x.core.websocket;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.AccessTokenValidator;
import com.project_x.core.security.AccessTokenValidator.ValidatedAccessToken;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.time.Clock;
import java.time.Instant;

/**
 * Authenticates STOMP sessions and limits what they can do.
 *
 * <ul>
 *   <li>CONNECT must carry {@code Authorization: Bearer <access token>} as a
 *       STOMP header (never in the URL, so it stays out of logs).</li>
 *   <li>SUBSCRIBE is only allowed to the user's own queues ({@code /user/queue/...}).</li>
 *   <li>SEND is only allowed to application handlers ({@code /app/...}).</li>
 *   <li>Any frame after the token expired is rejected.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    static final String AUTHORIZATION_HEADER = "Authorization";
    static final String BEARER_PREFIX = "Bearer ";
    static final String USER_QUEUE_PREFIX = "/user/queue/";
    static final String APPLICATION_PREFIX = "/app/";

    private final AccessTokenValidator accessTokenValidator;
    private final WebSocketSessionRegistry sessionRegistry;
    private final Clock clock = Clock.systemUTC();

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message; // heartbeats and internal messages
        }

        StompCommand command = accessor.getCommand();
        switch (command) {
            case CONNECT, STOMP -> authenticate(accessor, message);
            case SUBSCRIBE -> {
                requireActiveSession(accessor, message);
                requireDestinationPrefix(accessor, message, USER_QUEUE_PREFIX);
            }
            case SEND -> {
                requireActiveSession(accessor, message);
                requireDestinationPrefix(accessor, message, APPLICATION_PREFIX);
            }
            case DISCONNECT -> {
                // always allowed
            }
            default -> requireActiveSession(accessor, message);
        }
        return message;
    }

    private void authenticate(StompHeaderAccessor accessor, Message<?> message) {
        String header = accessor.getFirstNativeHeader(AUTHORIZATION_HEADER);
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            throw new MessageDeliveryException(message, "Missing bearer access token");
        }

        ValidatedAccessToken token;
        try {
            token = accessTokenValidator.validate(header.substring(BEARER_PREFIX.length()));
        } catch (InvalidCredentialException | ResourceNotFoundException exception) {
            throw new MessageDeliveryException(message, "Your session is invalid or has expired. Please log in again.");
        }

        accessor.setUser(new StompPrincipal(token.identity(), token.expiresAt()));
        if (accessor.getSessionId() != null) {
            sessionRegistry.markAuthenticated(accessor.getSessionId(), token.expiresAt());
        }
    }

    private void requireActiveSession(StompHeaderAccessor accessor, Message<?> message) {
        Principal user = accessor.getUser();
        if (!(user instanceof StompPrincipal principal)) {
            throw new MessageDeliveryException(message, "Not authenticated");
        }
        if (principal.isExpired(Instant.now(clock))) {
            throw new MessageDeliveryException(message, "Access token expired");
        }
    }

    private static void requireDestinationPrefix(StompHeaderAccessor accessor, Message<?> message, String prefix) {
        String destination = accessor.getDestination();
        if (destination == null || !destination.startsWith(prefix) || destination.contains("..")) {
            throw new MessageDeliveryException(message, "Destination not allowed: " + destination);
        }
    }
}
