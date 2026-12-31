package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/reset.properties")
class AdminBootstrapPasswordResetIT extends AdminBootstrapPasswordResetSeededMvcItBase {

    @Test
    void flagOnRewritesHashAndAdminLoginReturns200() throws Exception {
        runBootstrap();
        String hash = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        assertTrue(hash.startsWith("$2a$12$"));
        assertTrue(passwordHasher.matches(AdminBootstrapPasswordResetItSupport.ENV_PASSWORD, hash));
        assertEquals(
                200,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.11"));
        assertEquals(
                401,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.11"));
    }

    @Test
    void secondRunWithFlagOnDoesNotRewriteMatchingHash() throws Exception {
        runBootstrap();
        String hashAfterReset = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        runBootstrap();
        assertEquals(hashAfterReset, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
    }

    @Test
    void resetLogsDoNotContainSecretOrEmail() throws Exception {
        String logs = AdminBootstrapItSupport.captureBootstrapLogs(this::runBootstrap);
        assertTrue(logs.contains("ADMIN BOOTSTRAP - RESET"));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ENV_PASSWORD));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.STORED_PASSWORD));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL));
        assertFalse(logs.contains("$2a$"));
    }

    @Test
    void idempotentResetLeavesLoginAttemptUntouched() throws Exception {
        runBootstrap();
        AdminBootstrapPasswordResetItSupport.lockEmail(
                jdbcTemplate, AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        runBootstrap();
        assertEquals(
                1,
                AdminBootstrapPasswordResetItSupport.emailLockCount(
                        jdbcTemplate, AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL));
    }

    @Test
    void resetKeepsSingleAdminRoleRow() throws Exception {
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
