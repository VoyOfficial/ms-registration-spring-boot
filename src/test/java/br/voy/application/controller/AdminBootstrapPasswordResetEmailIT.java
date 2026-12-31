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
            "voy.security.admin.email=new-admin@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class AdminBootstrapPasswordResetEmailIT {

    private static final String OLD_EMAIL = "old-admin@voy.test";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.noAdminUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired PasswordHasher passwordHasher;

    @Autowired MockMvc mockMvc;

    @BeforeEach
    void seedAdminWithOldEmail() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
        AdminBootstrapPasswordResetItSupport.seedAdmin(
                jdbcTemplate,
                passwordHasher,
                OLD_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
    }

    @AfterEach
    void cleanup() {
        AdminBootstrapPasswordResetItSupport.clean(jdbcTemplate);
    }

    @Test
    void resetUpdatesAdminEmail() throws Exception {
        adminBootstrap.run(new DefaultApplicationArguments());
        assertEquals(
                "new-admin@voy.test",
                AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        assertEquals(
                200,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        "new-admin@voy.test",
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.13"));
        assertEquals(
                401,
                AdminBootstrapPasswordResetItSupport.login(
                        mockMvc,
                        OLD_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.13"));
    }
}
