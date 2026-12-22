package com.project_x.core.security;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.user.entity.User;
import com.project_x.user.service.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Validates a bearer access token outside the HTTP filter chain (for example
 * on a WebSocket CONNECT) with the same rules as {@link JwtFilter}: valid
 * signature and expiry, access token only, known user, current session.
 */
@Component
@RequiredArgsConstructor
public class AccessTokenValidator {

    private final JwtUtil jwtUtil;
    private final UserService userService;

    public ValidatedAccessToken validate(String token) {
        if (token == null || token.isBlank()) {
            throw new InvalidCredentialException("Access token is required");
        }

        Jwt jwt = jwtUtil.decodeJwt(token);
        jwtUtil.requireAccessToken(jwt);

        String email = jwt.getSubject();
        if (email == null || email.isBlank()) {
            throw new InvalidCredentialException("Token does not identify a user");
        }

        User user = userService.findUserByEmail(email);
        Number tokenSessionVersion = jwt.getClaim("sessionVersion");
        if (tokenSessionVersion == null || tokenSessionVersion.longValue() != user.getSessionVersion()) {
            throw new InvalidCredentialException("Token session is no longer valid");
        }

        return new ValidatedAccessToken(
                user,
                jwtUtil.initialiseAuthenticationIdentity(jwt),
                jwt.getExpiresAt()
        );
    }

    public record ValidatedAccessToken(
            User user,
            AuthenticationIdentity identity,
            Instant expiresAt
    ) {
    }
}
