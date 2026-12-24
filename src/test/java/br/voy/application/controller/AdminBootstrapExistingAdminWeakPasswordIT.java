package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import br.voy.infrastructure.config.security.AdminBootstrap;
import org.junit.jupiter.api.AfterEach;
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

    private static final String SEED_EMAIL = "seed-admin@voy.test";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @AfterEach
    void deleteSeed() {
        jdbcTemplate.update(
                "DELETE FROM registration.user_role WHERE user_id IN "
                        + "(SELECT id FROM registration.\"user\" WHERE email = ?)",
                SEED_EMAIL);
        jdbcTemplate.update("DELETE FROM registration.\"user\" WHERE email = ?", SEED_EMAIL);
    }

    @Test
    void existingAdminDoesNotWarnAboutALeftoverWeakPassword() throws Exception {
        deleteSeed();
        jdbcTemplate.update(
                "INSERT INTO registration.\"user\" (email, password_hash) VALUES (?, ?)",
                SEED_EMAIL,
                "seed-hash");
        Long userId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?",
                        Long.class,
                        SEED_EMAIL);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'ADMIN'",
                userId);
        int adminsBefore = AdminBootstrapItSupport.adminCount(jdbcTemplate);
        String logs =
                AdminBootstrapItSupport.captureBootstrapLogs(
                        () -> adminBootstrap.run(new DefaultApplicationArguments()));
        assertFalse(logs.contains("does not meet the password policy"));
        assertFalse(logs.contains("weak-admin"));
        assertEquals(adminsBefore, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }
}
