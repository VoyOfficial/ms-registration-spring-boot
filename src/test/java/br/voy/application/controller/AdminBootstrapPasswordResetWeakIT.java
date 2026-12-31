package br.voy.application.controller;

// C3 weak reset

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=weak-admin",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetWeakIT extends AdminBootstrapPasswordResetMvcItBase {

    @BeforeEach
    void seedAdmin() {
        seedDefaultAdmin();
    }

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
