package br.voy.application.controller;

// C1 flag off

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.admin.password-reset=false"
        })
class AdminBootstrapPasswordResetFlagOffIT extends AdminBootstrapPasswordResetMvcItBase {

    @BeforeEach
    void seedDivergentAdmin() {
        seedDefaultAdmin();
    }

    @Test
    void flagOffDoesNotRewriteExistingAdminHash() throws Exception {
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        runBootstrap();
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(
                401,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.10"));
        assertEquals(
                200,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.10"));
    }
}
