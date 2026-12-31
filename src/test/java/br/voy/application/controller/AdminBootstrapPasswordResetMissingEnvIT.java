package br.voy.application.controller;

// C5 missing env

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=",
            "voy.security.admin.initial-password=",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetMissingEnvIT extends AdminBootstrapPasswordResetItBase {

    @BeforeEach
    void seedAdmin() {
        seedDefaultAdmin();
    }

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
