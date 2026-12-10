package br.voy.domain.ports;

/**
 * Logged-in user, when this service has a user session.
 *
 * <p>Implementations return null for an anonymous call. A shared API access token is not a user id,
 * and a client-supplied id must not be treated as authentication.
 */
public interface CurrentUserPort {

    /**
     * @return the authenticated user id, or null when no user session exists
     */
    Long getCurrentUserId();
}
