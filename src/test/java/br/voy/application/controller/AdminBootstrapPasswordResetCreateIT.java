package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import br.voy.infrastructure.config.security.AdminBootstrap;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
class AdminBootstrapPasswordResetCreateIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void cleanDatabase() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
    }

    @AfterEach
    void cleanup() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
    }

    @Test
    void flagOnWithoutAdminCreatesOnce() throws Exception {
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(1, AdminBootstrapItSupport.adminCount(jdbcTemplate));
        assertEquals(1, AdminBootstrapItSupport.userCount(jdbcTemplate));
    }
}
