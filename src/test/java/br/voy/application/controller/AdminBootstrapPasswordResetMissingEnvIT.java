package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/missing-env.properties")
class AdminBootstrapPasswordResetMissingEnvIT extends AdminBootstrapPasswordResetSeededItBase {

    @Test
    void missingEnvDoesNotResetOrCreate() throws Exception {
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        runBootstrap();
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        assertTrue(
                passwordHasher.matches(
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD, hashBefore));
    }
}
