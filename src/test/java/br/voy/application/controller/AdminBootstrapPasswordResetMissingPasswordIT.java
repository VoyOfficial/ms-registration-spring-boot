package br.voy.application.controller;

// C5 missing password

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetMissingPasswordIT extends AdminBootstrapPasswordResetItBase {

    @BeforeEach
    void seedAdmin() {
        seedDefaultAdmin();
    }

    @Test
    void missingPasswordDoesNotResetOrCreate() throws Exception {
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        String logs = AdminBootstrapItSupport.captureBootstrapLogs(this::runBootstrap);
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        assertFalse(logs.contains("ADMIN BOOTSTRAP - RESET"));
        assertFalse(logs.contains("does not meet the password policy"));
        cleanDatabase();
        runBootstrap();
        assertEquals(0, AdminBootstrapItSupport.userCount(jdbcTemplate));
        assertEquals(0, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
