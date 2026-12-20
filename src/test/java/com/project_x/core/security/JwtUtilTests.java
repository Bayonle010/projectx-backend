package com.project_x.core.security;

import com.project_x.core.exception.InvalidCredentialException;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtUtilTests {

    private final JwtUtil jwtUtil = new JwtUtil(null, null);

    @Test
    void acceptsAccessToken() {
        assertThatCode(() -> jwtUtil.requireAccessToken(tokenWithType("ACCESS")))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsRefreshToken() {
        assertThatThrownBy(() -> jwtUtil.requireAccessToken(tokenWithType("REFRESH")))
                .isInstanceOf(InvalidCredentialException.class);
    }

    @Test
    void rejectsTokenWithoutType() {
        Jwt token = Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("user@example.com")
                .build();

        assertThatThrownBy(() -> jwtUtil.requireAccessToken(token))
                .isInstanceOf(InvalidCredentialException.class);
    }

    private Jwt tokenWithType(String tokenType) {
        return Jwt.withTokenValue("token")
                .header("alg", "RS256")
                .subject("user@example.com")
                .claim("tokenType", tokenType)
                .build();
    }
}
