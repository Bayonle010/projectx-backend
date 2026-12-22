package com.project_x.core.security;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.security.model.AuthenticationIdentity;
import com.project_x.user.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class JwtUtil {

    private static final long ACCESS_TOKEN_DURATION_FOR_USER_IN_SEC =1 * 60 * 60;  // set to 1 hour

    private static final long ACCESS_TOKEN_DURATION_FOR_ADMIN_IN_SEC = 10 * 60L; // set to 10 minutes

    private static final long REFRESH_TOKEN_DURATION_FOR_USER_IN_SEC =   Duration.ofDays(365).getSeconds(); // set to 1 year

    private static final long REFRESH_TOKEN_DURATION_FOR_ADMIN_IN_SEC = 1 * 60 * 60L; // set to 1 hour

    private static final String ISSUER = "project-x";

    private static final String TOKEN_TYPE_CLAIM = "tokenType";

    private static final String ACCESS_TOKEN_TYPE = "ACCESS";

    private static final String REFRESH_TOKEN_TYPE = "REFRESH";

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;

    public JwtUtil(JwtEncoder jwtEncoder, JwtDecoder jwtDecoder) {
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
    }


    /* ------------------------------------------------------------------
     * ACCESS TOKEN
     * ------------------------------------------------------------------ */

    public String generateAccessTokenForUser(User user){
        return generateAccessToken(user, ACCESS_TOKEN_DURATION_FOR_USER_IN_SEC);
    }

    public String generateAccessTokenForAdmin(User user) {
        return generateAccessToken(user, ACCESS_TOKEN_DURATION_FOR_ADMIN_IN_SEC);
    }


    private String generateAccessToken(User user, long durationSeconds) {
        List<String> roles = user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).filter(Objects::nonNull)
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .collect(Collectors.toList());


        if (roles.isEmpty()) {
            // default role depending on userType if you prefer
            roles.add("ROLE_USER");
        }

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(durationSeconds))
                .subject(user.getEmail())
                .claim("roles", roles)
                .claim("firstName", user.getFirstname())
                .claim("lastName", user.getLastname())
                .claim("id", user.getId().toString())
                .claim("userType", user.getUserType())
                .claim(TOKEN_TYPE_CLAIM, ACCESS_TOKEN_TYPE)
                .claim("sessionVersion", user.getSessionVersion())
                .build();


        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }


    /* ------------------------------------------------------------------
     * REFRESH TOKENS
     * ------------------------------------------------------------------ */

    public String generateRefreshTokenForUser(User user) {
        return generateRefreshToken(user, REFRESH_TOKEN_DURATION_FOR_USER_IN_SEC);
    }

    public String generateRefreshTokenForAdmin(User user) {
        return generateRefreshToken(user, REFRESH_TOKEN_DURATION_FOR_ADMIN_IN_SEC);
    }

    private String generateRefreshToken(User user, long durationSeconds) {

        List<String> roles = user.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority).filter(Objects::nonNull)
                .map(role -> role.startsWith("ROLE_") ? role : "ROLE_" + role)
                .collect(Collectors.toList());

        if (roles.isEmpty()) {
            roles.add("ROLE_USER");
        }

        String tokenId = UUID.randomUUID().toString();

        Instant now = Instant.now();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(durationSeconds))
                .subject(user.getEmail())
                .claim("firstName", user.getFirstname())
                .claim("lastName", user.getLastname())
                .claim("id", user.getId())
                .claim("tokenId", tokenId)
                .claim(TOKEN_TYPE_CLAIM, REFRESH_TOKEN_TYPE)
                .claim("sessionVersion", user.getSessionVersion())
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }


    /* ------------------------------------------------------------------
     * DECODING & UTILITIES
     * ------------------------------------------------------------------ */

    public Jwt decodeJwt(String token) {
        try {
            return jwtDecoder.decode(token);
        } catch (JwtException e) {
            throw new InvalidCredentialException("Invalid or expired token");
        }
    }

    /**
     * Rejects any token that is not an access token, such as a refresh token,
     * so it cannot be used to call protected endpoints.
     */
    public void requireAccessToken(Jwt jwt) {
        if (!ACCESS_TOKEN_TYPE.equals(jwt.getClaimAsString(TOKEN_TYPE_CLAIM))) {
            throw new InvalidCredentialException("Token is not an access token");
        }
    }

    public Collection<? extends GrantedAuthority> extractAuthorities(Jwt jwt) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        if (roles == null) {
            return List.of();
        }
        return roles.stream()
                .map(SimpleGrantedAuthority::new)
                .collect(Collectors.toList());
    }

    public AuthenticationIdentity initialiseAuthenticationIdentity(Jwt jwt) {
        try {
            return AuthenticationIdentity.builder()
                    .id(jwt.getClaim("id"))
                    .firstName(jwt.getClaim("firstName"))
                    .lastName(jwt.getClaim("lastName"))
                    .email(jwt.getSubject())
                    .userType(jwt.getClaim("userType"))
                    .build();
        } catch (Exception e) {
            throw new InvalidCredentialException("Failed to build authentication identity from JWT");
        }
    }
}
