package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
class AdminBootstrapPasswordResetIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired PasswordHasher passwordHasher;

    @Autowired MockMvc mockMvc;

    @BeforeEach
    void seedDivergentAdmin() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
        AdminBootstrapPasswordResetItSupport.seedAdmin(
                jdbcTemplate,
                passwordHasher,
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
    }

    @AfterEach
    void cleanup() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
    }

    @Test
    void flagOnRewritesHashAndAdminLoginReturns200() throws Exception {
        adminBootstrap.run(new DefaultApplicationArguments());
        String hash = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        assertTrue(hash.startsWith("$2a$12$"));
        assertTrue(passwordHasher.matches(AdminBootstrapPasswordResetItSupport.ENV_PASSWORD, hash));
        assertEquals(
                200,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.11"));
        assertEquals(
                401,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.11"));
    }

    @Test
    void secondRunWithFlagOnDoesNotRewriteMatchingHash() throws Exception {
        adminBootstrap.run(new DefaultApplicationArguments());
        String hashAfterReset = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(hashAfterReset, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
    }

    @Test
    void resetLogsDoNotContainSecretOrEmail() throws Exception {
        String logs =
                AdminBootstrapItSupport.captureBootstrapLogs(
                        () -> adminBootstrap.run(new DefaultApplicationArguments()));
        assertTrue(logs.contains("ADMIN BOOTSTRAP - RESET"));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ENV_PASSWORD));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.STORED_PASSWORD));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL));
        assertFalse(logs.contains("$2a$"));
    }

    @Test
    void idempotentResetLeavesLoginAttemptUntouched() throws Exception {
        adminBootstrap.run(new DefaultApplicationArguments());
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', ?, 5, NOW(), NOW() + INTERVAL '15 minutes')",
                AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        adminBootstrap.run(new DefaultApplicationArguments());
        Integer remaining =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL);
        assertEquals(1, remaining);
    }

    @Test
    void resetKeepsSingleAdminRoleRow() throws Exception {
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
