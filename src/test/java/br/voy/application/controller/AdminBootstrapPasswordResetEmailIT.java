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
        runBootstrap();
        assertEquals(
                "new-admin@voy.test",
                AdminBootstrapPasswordResetItSupport.adminEmail(jdbcTemplate));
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
