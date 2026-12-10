package br.voy.application.util;

import br.voy.domain.ports.CurrentUserPort;
import org.springframework.stereotype.Component;

/**
 * Resolves the current user id for per-user flags such as {@code isSaved}.
 *
 * <p>There is no user session in this service. {@code Authorization: Bearer} is a shared API access
 * token, not a user principal, so this lookup cannot discover who is logged in. It returns null on
 * purpose. Callers must treat that as anonymous and leave {@code isSaved} false. Do not trust a
 * client-supplied user id until a real login exists.
 */
@Component
public class CurrentUserHelper implements CurrentUserPort {

    @Override
    public Long getCurrentUserId() {
        return null;
    }

    /**
     * @return false until user login exists. The API access token is not a user session.
     */
    public boolean isUserAuthenticated() {
        return false;
    }
}
