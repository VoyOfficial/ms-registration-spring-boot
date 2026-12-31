package br.voy.application.controller;

// C4 email change

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=new-admin@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetEmailIT extends AdminBootstrapPasswordResetMvcItBase {

    private static final String OLD_EMAIL = "old-admin@voy.test";

    @BeforeEach
    void seedAdminWithOldEmail() {
        cleanDatabase();
        AdminBootstrapPasswordResetItSupport.seedAdmin(
                jdbcTemplate,
                passwordHasher,
                OLD_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
    }

    @Test
    void resetUpdatesAdminEmail() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', ?, 5, NOW(), NOW() + INTERVAL '15 minutes')",
                OLD_EMAIL);
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', ?, 5, NOW(), NOW() + INTERVAL '15 minutes')",
                "new-admin@voy.test");
        runBootstrap();
        assertEquals(
                "new-admin@voy.test",
                AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        Integer oldEmailLocks =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        OLD_EMAIL);
        Integer newEmailLocks =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        "new-admin@voy.test");
        assertEquals(0, oldEmailLocks);
        assertEquals(0, newEmailLocks);
        assertEquals(
                200,
                login(
                        "new-admin@voy.test",
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.13"));
        assertEquals(
                401,
                login(
                        OLD_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.13"));
    }
}
