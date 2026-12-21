package com.project_x.core.websocket;

import com.project_x.core.security.model.AuthenticationIdentity;

import java.security.Principal;
import java.time.Instant;

/**
 * The authenticated user of a STOMP session.
 *
 * <p>Differs from HTTP because a socket is authenticated once, on CONNECT,
 * and then lives on: it keeps the token's expiry so later frames can be
 * refused, and its name is the user id (HTTP's principal name is the email)
 * so {@code convertAndSendToUser(userId, ...)} reaches the user's sessions.</p>
 */
public record StompPrincipal(
        AuthenticationIdentity identity,
        Instant tokenExpiresAt
) implements Principal {

    @Override
    public String getName() {
        return identity.getId();
    }

    public boolean isExpired(Instant now) {
        return tokenExpiresAt != null && !now.isBefore(tokenExpiresAt);
    }
}
