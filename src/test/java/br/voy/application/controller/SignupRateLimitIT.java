package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        properties = {
            "voy.security.require-api-token=false",
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class SignupRateLimitIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAttempts() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
    }

    @Test
    void signupCapIsIpOnlyAndIndependentFromLogin() throws Exception {
        String ip = uniqueIp();
        String otherIp = uniqueIp();
        String existing = uniqueEmail();
        assertEquals(201, signup(existing, ip).getResponse().getStatus());
        assertEquals(409, signup(existing, ip).getResponse().getStatus());
        assertEquals(422, signupBody("{}", ip).getResponse().getStatus());
        for (int i = 0; i < 8; i++) {
            assertEquals(201, signup(uniqueEmail(), ip).getResponse().getStatus());
        }
        MvcResult locked = signup(uniqueEmail(), ip);
        assertEquals(429, locked.getResponse().getStatus());
        String retryAfter = locked.getResponse().getHeader("Retry-After");
        assertNotNull(retryAfter);
        int retryAfterSeconds = Integer.parseInt(retryAfter);
        assertTrue(retryAfterSeconds >= 840 && retryAfterSeconds <= 900);
        assertTrue(
                locked.getResponse()
                        .getContentAsString()
                        .contains("Too many signup attempts. Try again later."));

        assertEquals(201, signup(uniqueEmail(), otherIp).getResponse().getStatus());

        String loginEmail = uniqueEmail();
        assertEquals(201, signup(loginEmail, otherIp).getResponse().getStatus());
        for (int i = 0; i < 5; i++) {
            assertEquals(401, login(loginEmail, "wrong-pass", ip).getResponse().getStatus());
        }
        assertEquals(429, login(loginEmail, "Secret1!", ip).getResponse().getStatus());
        assertEquals(201, signup(uniqueEmail(), otherIp).getResponse().getStatus());
        assertEquals(429, login(loginEmail, "Secret1!", otherIp).getResponse().getStatus());
        String fresh = uniqueEmail();
        assertEquals(201, signup(fresh, otherIp).getResponse().getStatus());
        assertEquals(200, login(fresh, "Secret1!", otherIp).getResponse().getStatus());
    }

    @Test
    void weakPassword422DoesNotConsumeSignupCap() throws Exception {
        String ip = uniqueIp();
        for (int i = 0; i < 12; i++) {
            String email = uniqueEmail();
            MvcResult rejected =
                    signupBody("{\"email\":\"" + email + "\",\"password\":\"secret-pass\"}", ip);
            assertEquals(422, rejected.getResponse().getStatus());
            assertEquals(
                    0,
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?",
                            Integer.class,
                            email));
        }
        for (int i = 0; i < 10; i++) {
            assertEquals(201, signup(uniqueEmail(), ip).getResponse().getStatus());
        }
        assertEquals(429, signup(uniqueEmail(), ip).getResponse().getStatus());
    }

    private MvcResult signup(String email, String ip) throws Exception {
        return signupBody("{\"email\":\"" + email + "\",\"password\":\"Secret1!\"}", ip);
    }

    private MvcResult signupBody(String json, String ip) throws Exception {
        return mockMvc.perform(
                        post("/v1/users")
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json))
                .andReturn();
    }

    private MvcResult login(String email, String password, String ip) throws Exception {
        return mockMvc.perform(
                        post("/v1/auth/login")
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\""
                                                + password
                                                + "\"}"))
                .andReturn();
    }

    private static String uniqueEmail() {
        return "su-" + UUID.randomUUID() + "@voy.test";
    }

    private static String uniqueIp() {
        int n = Math.abs(UUID.randomUUID().hashCode());
        return "198.51." + ((n >> 8) & 0xff) + "." + (n & 0xff);
    }
}
