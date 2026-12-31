package br.voy.application.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import br.voy.domain.ports.PasswordHasher;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

final class AdminBootstrapPasswordResetItSupport {

    static final String STORED_PASSWORD = "Stored1!pass";

    static final String ENV_PASSWORD = "Admin1!pass";

    static final String ADMIN_EMAIL = "admin-reset@voy.test";

    private AdminBootstrapPasswordResetItSupport() {}

    static void clean(JdbcTemplate jdbcTemplate) {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
        jdbcTemplate.update("DELETE FROM registration.user_saved_places");
        jdbcTemplate.update("DELETE FROM registration.user_role");
        jdbcTemplate.update("DELETE FROM registration.curator");
        jdbcTemplate.update("DELETE FROM registration.\"user\"");
    }

    static void lockEmail(JdbcTemplate jdbcTemplate, String email) {
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', ?, 5, NOW(), NOW() + INTERVAL '15 minutes')",
                email);
    }

    static int emailLockCount(JdbcTemplate jdbcTemplate, String email) {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        email);
        return count == null ? 0 : count;
    }

    static long seedAdmin(
            JdbcTemplate jdbcTemplate,
            PasswordHasher passwordHasher,
            String email,
            String password) {
        jdbcTemplate.update(
                "INSERT INTO registration.\"user\" (name, email, password_hash) VALUES ('Admin', ?, ?)",
                email,
                passwordHasher.hash(password));
        Long userId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?", Long.class, email);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'ADMIN'",
                userId);
        return userId;
    }

    static long seedUser(
            JdbcTemplate jdbcTemplate,
            PasswordHasher passwordHasher,
            String email,
            String password) {
        jdbcTemplate.update(
                "INSERT INTO registration.\"user\" (name, email, password_hash) VALUES ('User', ?, ?)",
                email,
                passwordHasher.hash(password));
        return jdbcTemplate.queryForObject(
                "SELECT id FROM registration.\"user\" WHERE email = ?", Long.class, email);
    }

    static String adminHash(JdbcTemplate jdbcTemplate) {
        return jdbcTemplate.queryForObject(
                "SELECT password_hash FROM registration.\"user\" u "
                        + "JOIN registration.user_role ur ON ur.user_id = u.id "
                        + "JOIN registration.role r ON r.id = ur.role_id "
                        + "WHERE r.name = 'ADMIN'",
                String.class);
    }

    static String adminEmail(JdbcTemplate jdbcTemplate) {
        return jdbcTemplate.queryForObject(
                "SELECT email FROM registration.\"user\" u "
                        + "JOIN registration.user_role ur ON ur.user_id = u.id "
                        + "JOIN registration.role r ON r.id = ur.role_id "
                        + "WHERE r.name = 'ADMIN'",
                String.class);
    }

    static int login(MockMvc mockMvc, String email, String password, String ip) throws Exception {
        MvcResult result =
                mockMvc.perform(
                                post("/v1/auth/login")
                                        .header("CF-Connecting-IP", ip)
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\""
                                                        + password
                                                        + "\"}"))
                        .andReturn();
        return result.getResponse().getStatus();
    }
}
