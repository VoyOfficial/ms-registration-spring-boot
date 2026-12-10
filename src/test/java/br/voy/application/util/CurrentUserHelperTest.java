package br.voy.application.util;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CurrentUserHelperTest {

    private final CurrentUserHelper helper = new CurrentUserHelper();

    @Test
    @DisplayName("Should return no user id because the API token is not a user session")
    void shouldReturnNullUntilUserLoginExists() {
        assertNull(helper.getCurrentUserId());
        assertFalse(helper.isUserAuthenticated());
    }
}
