package br.voy.application.controller;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;

final class AdminBootstrapItSupport {

    private AdminBootstrapItSupport() {}

    static String captureBootstrapLogs(BootstrapAction action) throws Exception {
        Logger bootstrap =
                (Logger)
                        LoggerFactory.getLogger(
                                "br.voy.infrastructure.config.security.AdminBootstrap");
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        bootstrap.addAppender(appender);
        try {
            action.run();
            return appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .collect(Collectors.joining("\n"));
        } finally {
            bootstrap.detachAppender(appender);
        }
    }

    @FunctionalInterface
    interface BootstrapAction {
        void run() throws Exception;
    }

    static int userCount(JdbcTemplate jdbcTemplate) {
        return count(jdbcTemplate, "SELECT COUNT(*) FROM registration.\"user\"");
    }

    static int adminCount(JdbcTemplate jdbcTemplate) {
        return count(
                jdbcTemplate,
                "SELECT COUNT(*) FROM registration.user_role ur "
                        + "JOIN registration.role r ON r.id = ur.role_id "
                        + "WHERE r.name = 'ADMIN'");
    }

    private static int count(JdbcTemplate jdbcTemplate, String sql) {
        Integer count = jdbcTemplate.queryForObject(sql, Integer.class);
        return count == null ? 0 : count;
    }
}
