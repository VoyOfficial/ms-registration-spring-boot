package br.voy.infrastructure.config.security;

import java.nio.charset.StandardCharsets;
import javax.crypto.spec.SecretKeySpec;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts a signed user JWT on the security context. The shared API access token is a different gate
 * and is left untouched. The user id claim is {@code userId}.
 */
@Component
public class JwtUserAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";

    private static final int HMAC_MIN_BYTES = 32;

    private final JwtDecoder jwtDecoder;

    public JwtUserAuthenticationFilter(
            @Value("${voy.security.jwt.hmac-secret:}") String hmacSecret) {
        this.jwtDecoder = decoder(hmacSecret);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, java.io.IOException {
        try {
            authenticate(request);
            filterChain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private void authenticate(HttpServletRequest request) {
        if (jwtDecoder == null) {
            return;
        }
        String token = bearer(request.getHeader(HttpHeaders.AUTHORIZATION));
        if (token == null || token.chars().filter(character -> character == '.').count() != 2) {
            return;
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            SecurityContextHolder.getContext().setAuthentication(new JwtUserAuthentication(jwt));
        } catch (JwtException ex) {
            SecurityContextHolder.clearContext();
        }
    }

    private static String bearer(String authorizationHeader) {
        if (authorizationHeader == null
                || !authorizationHeader.regionMatches(
                        true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return null;
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        return token.isEmpty() ? null : token;
    }

    private static JwtDecoder decoder(String hmacSecret) {
        if (hmacSecret == null) {
            return null;
        }
        byte[] secret = hmacSecret.getBytes(StandardCharsets.UTF_8);
        if (secret.length < HMAC_MIN_BYTES) {
            return null;
        }
        return NimbusJwtDecoder.withSecretKey(new SecretKeySpec(secret, "HmacSHA256")).build();
    }

    public static final class JwtUserAuthentication implements Authentication {

        private final Jwt jwt;

        public JwtUserAuthentication(Jwt jwt) {
            this.jwt = jwt;
        }

        @Override
        public Object getPrincipal() {
            return jwt;
        }

        @Override
        public boolean isAuthenticated() {
            return true;
        }

        @Override
        public String getName() {
            return jwt.getSubject();
        }

        @Override
        public Object getCredentials() {
            return jwt.getTokenValue();
        }

        @Override
        public Object getDetails() {
            return null;
        }

        @Override
        public java.util.Collection<? extends GrantedAuthority> getAuthorities() {
            return java.util.List.of();
        }

        @Override
        public void setAuthenticated(boolean isAuthenticated) {
            if (!isAuthenticated) {
                throw new IllegalArgumentException("cannot revoke");
            }
        }
    }
}
