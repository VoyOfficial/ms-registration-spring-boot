package br.voy.application.controller;

// C5 create once

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetCreateIT extends AdminBootstrapPasswordResetItBase {

    @BeforeEach
    void prepareEmptyDatabase() {
        cleanDatabase();
    }

    @Test
    void flagOnWithoutAdminCreatesOnce() throws Exception {
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        assertEquals(1, AdminBootstrapItSupport.userCount(jdbcTemplate));
    }
}
