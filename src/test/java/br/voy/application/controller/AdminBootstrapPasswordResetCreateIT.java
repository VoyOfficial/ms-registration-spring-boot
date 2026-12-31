package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/create.properties")
class AdminBootstrapPasswordResetCreateIT extends AdminBootstrapPasswordResetEmptyItBase {

    @Test
    void flagOnWithoutAdminCreatesOnce() throws Exception {
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        assertEquals(1, AdminBootstrapItSupport.userCount(jdbcTemplate));
    }
}
