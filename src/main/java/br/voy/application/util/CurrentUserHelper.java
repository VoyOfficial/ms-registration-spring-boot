package br.voy.application.util;

import br.voy.domain.ports.CurrentUserPort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Resolves the current user id from the JWT placed on the security context by {@code X-User-Token}.
 * {@code Authorization: Bearer} remains the shared API access token and is not a user principal.
 * Returns null when the request is anonymous.
 */
@Component
public class CurrentUserHelper implements CurrentUserPort {

    @Override
    public Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        String name = authentication.getName();
        if (name == null || name.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(name);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    /** True only when {@link #getCurrentUserId()} returns a user id. */
    public boolean isUserAuthenticated() {
        return getCurrentUserId() != null;
    }
}
