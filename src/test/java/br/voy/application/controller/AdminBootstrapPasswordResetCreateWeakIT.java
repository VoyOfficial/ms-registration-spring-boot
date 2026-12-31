package br.voy.application.controller;

// C5 create weak

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=weak-admin",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetCreateWeakIT extends AdminBootstrapPasswordResetItBase {

    @BeforeEach
    void prepareEmptyDatabase() {
        cleanDatabase();
    }

    @Test
    void flagOnWeakPasswordDoesNotCreateAdmin() throws Exception {
        runBootstrap();
        assertEquals(0, AdminBootstrapItSupport.userCount(jdbcTemplate));
        assertEquals(0, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
