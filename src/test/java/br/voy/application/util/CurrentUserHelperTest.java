package br.voy.application.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.config.security.JwtUserAuthenticationFilter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;

class CurrentUserHelperTest {

    private final CurrentUserHelper helper = new CurrentUserHelper();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Anonymous request has no current user")
    void anonymousRequestHasNoCurrentUser() {
        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }

    @Test
    @DisplayName("UserIdAuthentication principal becomes the current user id")
    void userIdAuthenticationBecomesCurrentUserId() {
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtUserAuthenticationFilter.UserIdAuthentication("42"));

        assertEquals(42L, helper.getCurrentUserId());
        assertTrue(helper.isUserAuthenticated());
    }

    @Test
    @DisplayName("Blank principal name has no current user")
    void blankPrincipalNameHasNoCurrentUser() {
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtUserAuthenticationFilter.UserIdAuthentication("  "));

        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }

    @Test
    @DisplayName("anonymousUser principal has no current user")
    void anonymousUserPrincipalHasNoCurrentUser() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new JwtUserAuthenticationFilter.UserIdAuthentication("anonymousUser"));

        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }

    @Test
    @DisplayName("Non-numeric principal has no current user")
    void nonNumericPrincipalHasNoCurrentUser() {
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtUserAuthenticationFilter.UserIdAuthentication("ada"));

        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }
}
