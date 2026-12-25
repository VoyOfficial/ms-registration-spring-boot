package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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
class AdminBootstrapWeakPasswordIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void skipsAdminCreationWhenInitialPasswordIsWeak() {
        assertEquals(0, AdminBootstrapItSupport.userCount(jdbcTemplate));
        assertEquals(0, AdminBootstrapItSupport.adminCount(jdbcTemplate));
    }

    @Test
    void warningDoesNotContainThePassword() throws Exception {
        String logs =
                AdminBootstrapItSupport.captureBootstrapLogs(
                        () -> adminBootstrap.run(new DefaultApplicationArguments()));
        assertTrue(logs.contains("does not meet the password policy"));
        assertFalse(logs.contains("weak-admin"));
        assertEquals(0, AdminBootstrapItSupport.userCount(jdbcTemplate));
    }
}
