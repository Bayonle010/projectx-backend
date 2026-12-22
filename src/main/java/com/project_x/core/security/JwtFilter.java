package com.project_x.core.security;

import com.project_x.core.exception.InvalidCredentialException;
import com.project_x.core.exception.ResourceNotFoundException;
import com.project_x.core.security.AccessTokenValidator.ValidatedAccessToken;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@Component
public class JwtFilter extends OncePerRequestFilter {
    private static final Logger log = LoggerFactory.getLogger(JwtFilter.class);

    private final AccessTokenValidator accessTokenValidator;
    private final CustomUserDetailsServiceImpl userDetailsService;
    private final CustomAuthEntryPoint authenticationEntryPoint;

    public JwtFilter(
            AccessTokenValidator accessTokenValidator,
            CustomUserDetailsServiceImpl userDetailsService,
            CustomAuthEntryPoint authenticationEntryPoint
    ) {
        this.accessTokenValidator = accessTokenValidator;
        this.userDetailsService = userDetailsService;
        this.authenticationEntryPoint = authenticationEntryPoint;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain
    ) throws ServletException, IOException {
        final String authHeader = request.getHeader(AUTHORIZATION);

        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        final String jwtToken = authHeader.substring(7);

        try {
            authenticateRequest(request, jwtToken);
        } catch (
                InvalidCredentialException
                | ResourceNotFoundException
                | AuthenticationException exception
        ) {
            SecurityContextHolder.clearContext();
            log.warn(
                    "JWT authentication rejected for {} {}: {}",
                    request.getMethod(),
                    request.getRequestURI(),
                    exception.getMessage()
            );
            authenticationEntryPoint.commence(
                    request,
                    response,
                    new BadCredentialsException(
                            "Your session is invalid or has expired. Please log in again.",
                            exception
                    )
            );
            return;
        }

        filterChain.doFilter(request, response);
    }

    private void authenticateRequest(HttpServletRequest request, String jwtToken)
    {
        // Same rules as the WebSocket CONNECT check: access token only, known user, current session.
        ValidatedAccessToken validatedToken = accessTokenValidator.validate(jwtToken);

        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            UserDetails userDetails = userDetailsService.loadUserByUsername(validatedToken.user().getEmail());

            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(
                            userDetails,
                            null,
                            userDetails.getAuthorities()
                    );
            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);

            request.setAttribute("AUTH_IDENTITY", validatedToken.identity());
        }
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return HttpMethod.OPTIONS.matches(request.getMethod())
                || PublicEndpointRegistry.isPublicRequest(request);
    }
}
