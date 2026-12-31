package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/create-weak.properties")
class AdminBootstrapPasswordResetCreateWeakIT extends AdminBootstrapPasswordResetEmptyItBase {

    @Test
    void flagOnWeakPasswordDoesNotCreateAdmin() throws Exception {
        runBootstrap();
        assertEquals(0, AdminBootstrapItSupport.userCount(jdbcTemplate));
        assertEquals(0, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
