package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.domain.ports.PasswordHasher;
import br.voy.infrastructure.config.security.AdminBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class AdminBootstrapPasswordResetRateLimitIT {

    private static final String CLIENT_IP = "203.0.113.15";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired PasswordHasher passwordHasher;

    @Autowired MockMvc mockMvc;

    @BeforeEach
    void seedLockedAdmin() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
        AdminBootstrapPasswordResetItSupport.seedAdmin(
                jdbcTemplate,
                passwordHasher,
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', ?, 5, NOW(), NOW() + INTERVAL '15 minutes')",
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('IP', ?, 3, NOW(), NULL)",
                CLIENT_IP);
    }

    @AfterEach
    void cleanup() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
    }

    @Test
    void resetClearsEmailLockAndLeavesIpCounter() throws Exception {
        assertEquals(
                429,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        CLIENT_IP));
        adminBootstrap.run(new DefaultApplicationArguments());
        Integer emailLocks =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        Integer ipRows =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'IP' AND attempt_key = ?",
                        Integer.class,
                        CLIENT_IP);
        assertEquals(0, emailLocks);
        assertEquals(1, ipRows);
        assertEquals(
                200,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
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
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        CLIENT_IP));
    }
}
