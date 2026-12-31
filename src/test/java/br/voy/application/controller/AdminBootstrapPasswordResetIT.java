package br.voy.application.controller;

// C2 reset

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetIT extends AdminBootstrapPasswordResetMvcItBase {

    @BeforeEach
    void seedDivergentAdmin() {
        seedDefaultAdmin();
    }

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
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', ?, 5, NOW(), NOW() + INTERVAL '15 minutes')",
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        runBootstrap();
        Integer remaining =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        assertEquals(1, remaining);
    }

    @Test
    void resetKeepsSingleAdminRoleRow() throws Exception {
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        runBootstrap();
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
