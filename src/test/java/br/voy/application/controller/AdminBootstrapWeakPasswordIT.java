package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.config.security.AdminBootstrap;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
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

    @Test
    void warningDoesNotContainThePassword() throws Exception {
        Logger bootstrap =
                (Logger)
                        LoggerFactory.getLogger(
                                "br.voy.infrastructure.config.security.AdminBootstrap");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        bootstrap.addAppender(appender);
        try {
            adminBootstrap.run(new DefaultApplicationArguments());
            String logs =
                    appender.list.stream()
                            .map(ILoggingEvent::getFormattedMessage)
                            .collect(Collectors.joining("\n"));
            assertTrue(logs.contains("does not meet the password policy"));
            assertFalse(logs.contains("weak-admin"));
        } finally {
            bootstrap.detachAppender(appender);
        }
        Integer users =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.\"user\"", Integer.class);
        assertEquals(0, users);
    }
}
