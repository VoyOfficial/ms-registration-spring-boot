package br.voy.application.controller;

import org.springframework.jdbc.core.JdbcTemplate;

final class AdminBootstrapItSupport {

    private AdminBootstrapItSupport() {}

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
