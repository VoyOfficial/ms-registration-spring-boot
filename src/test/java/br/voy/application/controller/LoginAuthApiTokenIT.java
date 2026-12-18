package br.voy.application.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "voy.security.require-api-token=true",
            "voy.security.api-access-token=test-api-access-token",
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=admin-initial-password",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class LoginAuthApiTokenIT {

    private static final String API_TOKEN = "test-api-access-token";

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
        flows = new AuthAcceptance(mockMvc, jdbcTemplate, objectMapper, API_TOKEN);
    }

    @Test
    void missingApiTokenIsRejectedBeforeLogin() throws Exception {
        mockMvc.perform(
                        post("/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ada@voy.test\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Missing or invalid API access token"));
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

    @Test
    void userTokenUsesItsOwnHeaderBesideTheApiToken() throws Exception {
        mockMvc.perform(
                        post("/v1/auth/login")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                .header("X-User-Token", "not-a-user-jwt")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"admin@voy.test\",\"password\":\"admin-initial-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }
}
