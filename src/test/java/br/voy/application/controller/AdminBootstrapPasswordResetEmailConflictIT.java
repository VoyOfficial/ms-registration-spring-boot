package br.voy.application.controller;

// C4 email conflict

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=taken@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=true"
        })
class AdminBootstrapPasswordResetEmailConflictIT extends AdminBootstrapPasswordResetMvcItBase {

    private static final String OLD_EMAIL = "old-admin@voy.test";

    private static final String TAKEN_EMAIL = "taken@voy.test";

    @BeforeEach
    void seedAdminAndTakenEmail() {
        cleanDatabase();
        AdminBootstrapPasswordResetItSupport.seedAdmin(
                jdbcTemplate,
                passwordHasher,
                OLD_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
        AdminBootstrapPasswordResetItSupport.seedUser(
                jdbcTemplate,
                passwordHasher,
                TAKEN_EMAIL,
                AdminBootstrapPasswordResetItSupport.STORED_PASSWORD);
    }

    @Test
    void conflictLeavesCredentialsUnchanged() throws Exception {
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        runBootstrap();
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(OLD_EMAIL, AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
        assertEquals(
                200,
                login(
                        OLD_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.14"));
        assertEquals(
                200,
                login(
                        TAKEN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.14"));
    }

    @Test
    void conflictLogsDoNotContainEmail() throws Exception {
        String logs = AdminBootstrapItSupport.captureBootstrapLogs(this::runBootstrap);
        assertTrue(logs.contains("ADMIN BOOTSTRAP - RESET SKIPPED"));
        assertFalse(logs.contains(OLD_EMAIL));
        assertFalse(logs.contains(TAKEN_EMAIL));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.ENV_PASSWORD));
        assertFalse(logs.contains(AdminBootstrapPasswordResetItSupport.STORED_PASSWORD));
    }
}
