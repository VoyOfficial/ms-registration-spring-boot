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
            "voy.security.admin.email=taken@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class AdminBootstrapPasswordResetEmailConflictIT {

    private static final String OLD_EMAIL = "old-admin@voy.test";

    private static final String TAKEN_EMAIL = "taken@voy.test";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired PasswordHasher passwordHasher;

    @Autowired MockMvc mockMvc;

    @BeforeEach
    void seedAdminAndTakenEmail() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
        AdminBootstrapPasswordResetItSupport.seedAdmin(
                jdbcTemplate,
                passwordHasher,
                OLD_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
        AdminBootstrapPasswordResetItSupport.seedUser(
                jdbcTemplate,
                passwordHasher,
                TAKEN_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
    }

    @AfterEach
    void cleanup() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
    }

    @Test
    void conflictLeavesCredentialsUnchanged() throws Exception {
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(OLD_EMAIL, AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        assertEquals(
                200,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        OLD_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.14"));
        assertEquals(
                200,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        TAKEN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.14"));
    }

    @Test
    void conflictLogsDoNotContainEmail() throws Exception {
        String logs =
                AdminBootstrapItSupport.captureBootstrapLogs(
                        () -> adminBootstrap.run(new DefaultApplicationArguments()));
        assertTrue(logs.contains("ADMIN BOOTSTRAP - RESET SKIPPED"));
        assertFalse(logs.contains(OLD_EMAIL));
        assertFalse(logs.contains(TAKEN_EMAIL));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ENV_PASSWORD));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.STORED_PASSWORD));
    }
}
