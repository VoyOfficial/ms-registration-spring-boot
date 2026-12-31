package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(locations = "classpath:admin-reset/email.properties")
class AdminBootstrapPasswordResetEmailIT extends AdminBootstrapPasswordResetMvcItBase {

    private static final String OLD_EMAIL = "old-admin@voy.test";

    private static final String NEW_EMAIL = "new-admin@voy.test";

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
        runBootstrap();
        assertEquals(NEW_EMAIL, AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        assertEquals(
                200,
                login(
                        NEW_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.13"));
        assertEquals(
                401,
                login(
                        OLD_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.13"));
    }

    @Test
    void resetClearsOldAndNewEmailLocks() throws Exception {
        AdminBootstrapPasswordResetItSupport.lockEmail(jdbcTemplate, OLD_EMAIL);
        AdminBootstrapPasswordResetItSupport.lockEmail(jdbcTemplate, NEW_EMAIL);
        runBootstrap();
        assertEquals(
                0, AdminBootstrapPasswordResetItSupport.emailLockCount(jdbcTemplate, OLD_EMAIL));
        assertEquals(
                0, AdminBootstrapPasswordResetItSupport.emailLockCount(jdbcTemplate, NEW_EMAIL));
        assertEquals(
                200,
                login(
                        NEW_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.16"));
    }
}
