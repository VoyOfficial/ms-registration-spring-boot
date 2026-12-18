package br.voy.application.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "voy.security.require-api-token=false",
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=admin-initial-password",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class LoginAuthIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.MAIN_URL);
    }

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired ObjectMapper objectMapper;

    private AuthAcceptance flows;

    @BeforeEach
    void setUp() {
        flows = new AuthAcceptance(mockMvc, jdbcTemplate, objectMapper, null);
    }

    @Test
    void validLoginReturnsTokenWithClaims() throws Exception {
        flows.validLoginReturnsTokenWithClaims();
    }

    @Test
    void wrongPasswordAndUnknownEmailReturnIdentical401() throws Exception {
        flows.wrongPasswordAndUnknownEmailReturnIdentical401();
    }

    @Test
    void invalidLoginAndSignupBodiesReturn422() throws Exception {
        flows.invalidLoginAndSignupBodiesReturn422();
    }

    @Test
    void rejectedTokensReturn401() throws Exception {
        flows.rejectedTokensReturn401();
    }

    @Test
    void curatorPlaceAccessFollowsRoleAndActiveFlag() throws Exception {
        flows.curatorPlaceAccessFollowsRoleAndActiveFlag();
    }

    @Test
    void adminCreatesCuratorAtomically() throws Exception {
        flows.adminCreatesCuratorAtomically();
    }

    @Test
    void publicSignupCannotSetRole() throws Exception {
        flows.publicSignupCannotSetRole();
    }

    @Test
    void passwordsAreStoredAsBcrypt() throws Exception {
        flows.passwordsAreStoredAsBcrypt();
    }
}
