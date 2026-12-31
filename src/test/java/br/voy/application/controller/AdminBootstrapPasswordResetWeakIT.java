package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/weak.properties")
class AdminBootstrapPasswordResetWeakIT extends AdminBootstrapPasswordResetSeededMvcItBase {

    @Test
    void weakResetPasswordLeavesStoredCredentials() throws Exception {
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        String logs = AdminBootstrapItSupport.captureBootstrapLogs(this::runBootstrap);
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        assertTrue(logs.contains("does not meet the password policy"));
        assertFalse(logs.contains("weak-admin"));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL));
        assertEquals(
                200,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.12"));
    }
}
