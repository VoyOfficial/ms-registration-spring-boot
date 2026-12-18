package br.voy.infrastructure.config.security;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import javax.servlet.FilterChain;
import javax.servlet.ServletException;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Reads the user JWT from {@code X-User-Token}. {@code Authorization: Bearer} stays with the shared
 * API access token. An invalid token leaves the request anonymous; protected use cases answer 401.
 */
public class JwtUserAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-User-Token";

    private final JwtDecoder jwtDecoder;

    public JwtUserAuthenticationFilter(String hmacSecret, String issuer, String audience) {
        byte[] secret = hmacSecret.getBytes(StandardCharsets.UTF_8);
        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withSecretKey(new SecretKeySpec(secret, "HmacSHA256")).build();
        decoder.setJwtValidator(
                new org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator<>(
                        new ExpirationRequiredValidator(),
                        new JwtTimestampValidator(),
                        new JwtIssuerValidator(issuer),
                        new AudienceValidator(audience)));
        this.jwtDecoder = decoder;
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
        String token = request.getHeader(HEADER);
        if (token == null || token.isBlank()) {
            return;
        }
        token = token.trim();
        if (token.regionMatches(true, 0, "Bearer ", 0, "Bearer ".length())) {
            token = token.substring("Bearer ".length()).trim();
        }
        if (token.chars().filter(character -> character == '.').count() != 2) {
            return;
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            Object userId = jwt.getClaim("userId");
            if (userId == null) {
                return;
            }
            SecurityContextHolder.getContext()
                    .setAuthentication(new UserIdAuthentication(String.valueOf(userId)));
        } catch (JwtException ex) {
            SecurityContextHolder.clearContext();
        }
    }

    static final class ExpirationRequiredValidator implements OAuth2TokenValidator<Jwt> {

        @Override
        public OAuth2TokenValidatorResult validate(Jwt token) {
            if (token.getExpiresAt() == null) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "exp is required", null));
            }
            return OAuth2TokenValidatorResult.success();
        }
    }

    static final class AudienceValidator implements OAuth2TokenValidator<Jwt> {

        private final String audience;

        AudienceValidator(String audience) {
            this.audience = audience;
        }

        @Override
        public OAuth2TokenValidatorResult validate(Jwt token) {
            List<String> audiences = token.getAudience();
            if (audiences != null && audiences.contains(audience)) {
                return OAuth2TokenValidatorResult.success();
            }
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "aud", null));
        }
    }

    static final class UserIdAuthentication implements Authentication {

        private final String userId;

        UserIdAuthentication(String userId) {
            this.userId = userId;
        }

        @Override
        public Collection<? extends GrantedAuthority> getAuthorities() {
            return List.of();
        }

        @Override
        public Object getCredentials() {
            return "";
        }

        @Override
        public Object getDetails() {
            return null;
        }

        @Override
        public Object getPrincipal() {
            return userId;
        }

        @Override
        public boolean isAuthenticated() {
            return true;
        }

        @Override
        public void setAuthenticated(boolean isAuthenticated) {
            if (!isAuthenticated) {
                throw new IllegalArgumentException("cannot revoke");
            }
        }

        @Override
        public String getName() {
            return userId;
        }
    }
}
