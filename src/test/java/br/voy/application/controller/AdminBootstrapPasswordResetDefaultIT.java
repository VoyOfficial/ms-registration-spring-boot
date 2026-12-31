package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.test.context.TestPropertySource;

@TestPropertySource(
        properties = {
            "spring.config.location=file:src/main/resources/application.yaml",
            "voy.security.admin.email=admin-reset@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.pagination.secret-key=voy-pagination-secret-test-2024",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "voy.security.require-api-token=false"
        })
class AdminBootstrapPasswordResetDefaultIT extends AdminBootstrapPasswordResetSeededMvcItBase {

    @Autowired Environment environment;

    @Test
    void absentResetFlagKeepsExistingAdminHash() throws Exception {
        assertEquals("5000", environment.getProperty("voy.places.fallback.timeout-ms"));
        assertEquals(
                Boolean.FALSE,
                environment.getProperty("voy.security.admin.password-reset", Boolean.class));
        String hashBefore = AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate);
        runBootstrap();
        assertEquals(hashBefore, AdminBootstrapPasswordResetItSupport.adminHash(jdbcTemplate));
        assertEquals(
                401,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.ENV_PASSWORD,
                        "203.0.113.17"));
        assertEquals(
                200,
                login(
                        AdminBootstrapPasswordResetItSupport.ADMIN_EMAIL,
                        AdminBootstrapPasswordResetItSupport.STORED_PASSWORD,
                        "203.0.113.17"));
    }
}
