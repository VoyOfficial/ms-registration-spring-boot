package br.voy.application.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.config.security.JwtUserAuthenticationFilter;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class CurrentUserHelperTest {

    private final CurrentUserHelper helper = new CurrentUserHelper();

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("The helper reads the numeric userId claim from the JWT")
    void readsUserIdClaim() {
        authenticate(jwt(Map.of("userId", 42L)));

        assertEquals(42L, helper.getCurrentUserId());
        assertTrue(helper.isUserAuthenticated());
    }

    @Test
    @DisplayName("A numeric userId string is accepted")
    void readsNumericUserIdString() {
        authenticate(jwt(Map.of("userId", "17")));

        assertEquals(17L, helper.getCurrentUserId());
    }

    @Test
    @DisplayName("No authentication returns null")
    void missingAuthenticationIsAnonymous() {
        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }

    @Test
    @DisplayName("A token without the userId claim returns null")
    void tokenWithoutUserIdClaimIsAnonymous() {
        authenticate(jwt(Map.of("scope", "read")));

        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }

    private static Jwt jwt(Map<String, Object> claims) {
        Jwt.Builder builder =
                Jwt.withTokenValue("signed-token")
                        .header("alg", "HS256")
                        .issuedAt(Instant.parse("2026-01-01T00:00:00Z"))
                        .expiresAt(Instant.parse("2026-01-02T00:00:00Z"));
        claims.forEach(builder::claim);
        return builder.build();
    }

    private static void authenticate(Jwt jwt) {
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtUserAuthenticationFilter.JwtUserAuthentication(jwt));
    }
}
