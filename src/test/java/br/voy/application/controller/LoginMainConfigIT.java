package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.config.LoginRateLimitProperties;
import br.voy.infrastructure.config.SignupRateLimitProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        properties = {
            "spring.config.location=file:src/main/resources/application.yaml",
            "voy.security.require-api-token=false",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "voy.security.pagination.secret-key=voy-pagination-secret-test-2024",
            "voy.security.admin.email=",
            "voy.security.admin.initial-password=",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class LoginMainConfigIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired MockMvc mockMvc;

    @Autowired ObjectMapper objectMapper;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired Environment environment;

    @Autowired LoginRateLimitProperties loginRateLimitProperties;

    @Autowired SignupRateLimitProperties signupRateLimitProperties;

    @BeforeEach
    void clearAttempts() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
    }

    @Test
    void mainYamlBootsSignupLoginAndAuthenticatedGet() throws Exception {
        assertEquals(
                "registration",
                environment.getProperty("spring.jpa.properties.hibernate.default_schema"));
        assertEquals(true, loginRateLimitProperties.isEnabled());
        assertEquals(5, loginRateLimitProperties.getEmailMaxFailures());
        assertEquals(20, loginRateLimitProperties.getIpMaxFailures());
        assertEquals(Duration.ofMinutes(15), loginRateLimitProperties.getWindow());
        assertEquals(Duration.ofMinutes(15), loginRateLimitProperties.getLockout());
        assertEquals(10, signupRateLimitProperties.getIpMaxAttempts());
        assertEquals(Duration.ofMinutes(15), signupRateLimitProperties.getWindow());
        assertEquals(Duration.ofMinutes(15), signupRateLimitProperties.getLockout());

        String email = "main-" + UUID.randomUUID() + "@voy.test";
        mockMvc.perform(
                        post("/v1/users")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isCreated());

        MvcResult login =
                mockMvc.perform(
                                post("/v1/auth/login")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"email\":\""
                                                        + email
                                                        + "\",\"password\":\"secret-pass\"}"))
                        .andExpect(status().isOk())
                        .andReturn();
        String token =
                objectMapper
                        .readTree(login.getResponse().getContentAsString())
                        .get("token")
                        .asText();
        assertFalse(token.isBlank());

        Long userId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?", Long.class, email);
        mockMvc.perform(get("/v1/users/" + userId).header("X-User-Token", token))
                .andExpect(status().isOk());
    }
}
