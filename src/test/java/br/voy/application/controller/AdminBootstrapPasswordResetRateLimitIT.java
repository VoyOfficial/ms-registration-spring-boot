package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/rate-limit.properties")
class AdminBootstrapPasswordResetRateLimitIT extends AdminBootstrapPasswordResetMvcItBase {

    private static final String CLIENT_IP = "203.0.113.15";

    @BeforeEach
    void seedLockedAdmin() {
        seedDefaultAdmin();
        AdminBootstrapPasswordResetItSupport.lockEmail(
                jdbcTemplate, AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('IP', ?, 3, NOW(), NULL)",
                CLIENT_IP);
    }

    @Test
    void resetClearsEmailLockAndLeavesIpCounter() throws Exception {
        assertEquals(
                429,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        CLIENT_IP));
        Integer ipFailuresBefore =
                jdbcTemplate.queryForObject(
                        "SELECT failure_count FROM registration.login_attempt WHERE scope = 'IP' AND attempt_key = ?",
                        Integer.class,
                        CLIENT_IP);
        runBootstrap();
        assertEquals(
                0,
                AdminBootstrapPasswordResetItSupport.emailLockCount(
                        jdbcTemplate, AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL));
        Integer ipFailuresAfter =
                jdbcTemplate.queryForObject(
                        "SELECT failure_count FROM registration.login_attempt WHERE scope = 'IP' AND attempt_key = ?",
                        Integer.class,
                        CLIENT_IP);
        assertEquals(ipFailuresBefore, ipFailuresAfter);
        assertEquals(3, ipFailuresAfter);
        assertEquals(
                200,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        CLIENT_IP));
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('IP', ?, 20, NOW(), NOW() + INTERVAL '15 minutes') "
                        + "ON CONFLICT (scope, attempt_key) DO UPDATE SET failure_count = 20, locked_until = NOW() + INTERVAL '15 minutes'",
                CLIENT_IP);
        assertEquals(
                429,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        CLIENT_IP));
    }
}
