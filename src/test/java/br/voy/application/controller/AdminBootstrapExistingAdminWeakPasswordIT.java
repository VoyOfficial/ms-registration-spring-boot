package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import br.voy.infrastructure.config.security.AdminBootstrap;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=weak-admin",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
class AdminBootstrapExistingAdminWeakPasswordIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void existingAdminDoesNotWarnAboutALeftoverWeakPassword() throws Exception {
        ensureAdminExists();
        int adminsBefore = AdminBootstrapItSupport.adminCount(jdbcTemplate);
        String logs =
                AdminBootstrapItSupport.captureBootstrapLogs(
                        () -> adminBootstrap.run(new DefaultApplicationArguments()));
        assertFalse(logs.contains("does not meet the password policy"));
        assertFalse(logs.contains("weak-admin"));
        assertEquals(adminsBefore, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }

    private void ensureAdminExists() {
        if (AdminBootstrapItSupport.adminCount(jdbcTemplate) > 0) {
            return;
        }
        jdbcTemplate.update(
                "INSERT INTO registration.\"user\" (email, password_hash) VALUES (?, ?)",
                "seed-admin@voy.test",
                "seed-hash");
        Long userId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?",
                        Long.class,
                        "seed-admin@voy.test");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'ADMIN'",
                userId);
    }
}
