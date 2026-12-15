package br.voy.application.util;

import br.voy.domain.ports.CurrentUserPort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/**
 * Reads the logged-in user from the Spring Security context.
 *
 * <p>The user id is the numeric JWT claim {@code userId}, the same value as {@code
 * registration.user.id}. The shared API access token is not a user principal. With no
 * authentication, or a token that does not carry {@code userId}, this returns null.
 */
@Component
public class CurrentUserHelper implements CurrentUserPort {

    /** Numeric {@code registration.user.id} carried by the user JWT. */
    public static final String USER_ID_CLAIM = "userId";

    @Override
    public Long getCurrentUserId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        if (!(authentication.getPrincipal() instanceof Jwt)) {
            return null;
        }
        return userId((Jwt) authentication.getPrincipal());
    }

    /** True only when {@link #getCurrentUserId()} returns a user id. */
    public boolean isUserAuthenticated() {
        return getCurrentUserId() != null;
    }

    private static Long userId(Jwt jwt) {
        Object claim = jwt.getClaim(USER_ID_CLAIM);
        if (claim instanceof Number) {
            return ((Number) claim).longValue();
        }
        if (claim instanceof String && ((String) claim).chars().allMatch(Character::isDigit)) {
            return Long.valueOf((String) claim);
        }
        return null;
    }
}
