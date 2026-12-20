package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
            "voy.security.admin.initial-password=admin-initial-password",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
class AdminBootstrapIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired AdminBootstrap adminBootstrap;

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void createsOneAdminAndDoesNotDuplicateIt() throws Exception {
        assertEquals(1, adminCount());
        String hash =
                jdbcTemplate.queryForObject(
                        "SELECT password_hash FROM registration.\"user\" u "
                                + "JOIN registration.user_role ur ON ur.user_id = u.id "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "WHERE r.name = 'ADMIN'",
                        String.class);
        assertTrue(hash.startsWith("$2a$12$"));
        assertNotEquals("admin-initial-password", hash);

        adminBootstrap.run(new DefaultApplicationArguments());

        assertEquals(1, adminCount());
    }

    private int adminCount() {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "WHERE r.name = 'ADMIN'",
                        Integer.class);
        return count == null ? 0 : count;
    }
}
