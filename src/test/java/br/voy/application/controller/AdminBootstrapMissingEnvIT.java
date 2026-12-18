package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(
        properties = {
            "voy.security.admin.email=",
            "voy.security.admin.initial-password=",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
class AdminBootstrapMissingEnvIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.NO_ADMIN_URL);
    }

    @Autowired JdbcTemplate jdbcTemplate;

    @Test
    void createsNothingWhenAdminEnvIsMissing() {
        Integer users =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.\"user\"", Integer.class);
        Integer admins =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "WHERE r.name = 'ADMIN'",
                        Integer.class);
        assertEquals(0, users);
        assertEquals(0, admins);
    }
}
