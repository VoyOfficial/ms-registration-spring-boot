package br.voy.application.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@SpringBootTest(
        properties = {
            "voy.security.require-api-token=true",
            "voy.security.api-access-token=test-api-access-token",
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class LoginAuthApiTokenIT extends AuthFlowBase {

    private static final String API_TOKEN = "test-api-access-token";

    @Override
    protected String apiToken() {
        return API_TOKEN;
    }

    @BeforeEach
    void clearAttempts() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
    }

    @Test
    void missingApiTokenIsRejectedBeforeLogin() throws Exception {
        mockMvc.perform(
                        post("/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ada@voy.test\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Missing or invalid API access token"))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(header().doesNotExist("X-User-Token"));
    }

    @Test
    void userTokenUsesItsOwnHeaderBesideTheApiToken() throws Exception {
        mockMvc.perform(
                        post("/v1/auth/login")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                .header("X-User-Token", "not-a-user-jwt")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"admin@voy.test\",\"password\":\"Admin1!pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(header().doesNotExist("X-User-Token"))
                .andExpect(header().doesNotExist(HttpHeaders.AUTHORIZATION));
    }
}
