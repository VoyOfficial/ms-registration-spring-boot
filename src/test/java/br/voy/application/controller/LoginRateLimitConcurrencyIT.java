package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

@SpringBootTest(
        properties = {
            "voy.security.require-api-token=false",
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=admin-initial-password",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.datasource.hikari.maximum-pool-size=20",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class LoginRateLimitConcurrencyIT {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
        registry.add("spring.datasource.hikari.maximum-pool-size", () -> "20");
        registry.add("spring.datasource.hikari.minimum-idle", () -> "0");
    }

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @BeforeEach
    void clearAttempts() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
    }

    @Test
    void parallelFailuresOnTheSameEmailAreAllCounted() throws Exception {
        String email = "cc-" + UUID.randomUUID() + "@voy.test";
        String ip = uniqueIp();
        signup(email, ip);
        int attempts = 12;
        List<Integer> statuses = fire(attempts, index -> login(email, "wrong-pass", ip));
        long unauthorized = statuses.stream().filter(status -> status == 401).count();
        Integer recorded =
                jdbcTemplate.queryForObject(
                        "SELECT failure_count FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ?",
                        Integer.class,
                        email);
        assertEquals(unauthorized, recorded.longValue());
        assertTrue(recorded >= 5);
        assertEquals(429, login(email, "secret-pass", ip));
    }

    @Test
    void parallelFailuresOnTheSameIpAreAllCounted() throws Exception {
        String ip = uniqueIp();
        int attempts = 24;
        List<Integer> statuses =
                fire(
                        attempts,
                        index ->
                                login(
                                        "cc-ip-" + index + "-" + UUID.randomUUID() + "@voy.test",
                                        "wrong-pass",
                                        ip));
        long unauthorized = statuses.stream().filter(status -> status == 401).count();
        Integer recorded =
                jdbcTemplate.queryForObject(
                        "SELECT failure_count FROM registration.login_attempt WHERE scope = 'IP' AND attempt_key = ?",
                        Integer.class,
                        ip);
        assertEquals(unauthorized, recorded.longValue());
        assertTrue(recorded >= 20);
        assertEquals(429, login("cc-after-" + UUID.randomUUID() + "@voy.test", "wrong-pass", ip));
    }

    @Test
    void parallelSignupsFromOneIpDoNotExceedTheCap() throws Exception {
        String ip = uniqueIp();
        int attempts = 16;
        List<Integer> statuses =
                fire(
                        attempts,
                        index ->
                                signupStatus(
                                        "cc-su-" + index + "-" + UUID.randomUUID() + "@voy.test",
                                        ip));
        long created = statuses.stream().filter(status -> status == 201).count();
        Integer recorded =
                jdbcTemplate.queryForObject(
                        "SELECT failure_count FROM registration.login_attempt WHERE scope = 'SIGNUP_IP' AND attempt_key = ?",
                        Integer.class,
                        ip);
        assertEquals(10, created);
        assertTrue(recorded >= 10);
        assertEquals(429, signupStatus("cc-su-after-" + UUID.randomUUID() + "@voy.test", ip));
    }

    private List<Integer> fire(int attempts, Attempt attempt) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                int index = i;
                tasks.add(() -> attempt.run(index));
            }
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : pool.invokeAll(tasks)) {
                statuses.add(future.get());
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    private void signup(String email, String ip) throws Exception {
        signupStatus(email, ip);
    }

    private int signupStatus(String email, String ip) throws Exception {
        return mockMvc.perform(
                        MockMvcRequestBuilders.post("/v1/users")
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\"secret-pass\"}"))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private int login(String email, String password, String ip) throws Exception {
        return mockMvc.perform(
                        MockMvcRequestBuilders.post("/v1/auth/login")
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\""
                                                + password
                                                + "\"}"))
                .andReturn()
                .getResponse()
                .getStatus();
    }

    private static String uniqueIp() {
        int n = Math.abs(UUID.randomUUID().hashCode());
        return "192.0." + ((n >> 8) & 0xff) + "." + (n & 0xff);
    }

    @FunctionalInterface
    private interface Attempt {
        int run(int index) throws Exception;
    }
}
