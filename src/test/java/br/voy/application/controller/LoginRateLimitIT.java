package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.ports.LoginAttemptPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
class LoginRateLimitIT {

    private static final String API_TOKEN = "test-api-access-token";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired MockMvc mockMvc;

    @Autowired JdbcTemplate jdbcTemplate;

    @Autowired ObjectMapper objectMapper;

    @Autowired LoginAttemptPort loginAttemptPort;

    @BeforeEach
    void clearAttempts() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
    }

    @Test
    void emailLockoutReturns429EvenWithCorrectPassword() throws Exception {
        String email = uniqueEmail();
        String ip = uniqueIp();
        signup(email, ip);
        for (int i = 0; i < 5; i++) {
            assertEquals(401, login(email, "wrong-pass", ip).getResponse().getStatus());
        }
        MvcResult locked = login(email, "secret-pass", ip);
        assertEquals(429, locked.getResponse().getStatus());
        assertRetryAfter(locked, 900);
        assertFalse(locked.getResponse().getContentAsString().contains(email));
    }

    @Test
    void ipLockoutReturns429AcrossEmails() throws Exception {
        String ip = uniqueIp();
        for (int i = 0; i < 20; i++) {
            assertEquals(401, login(uniqueEmail(), "wrong-pass", ip).getResponse().getStatus());
        }
        MvcResult locked = login(uniqueEmail(), "wrong-pass", ip);
        assertEquals(429, locked.getResponse().getStatus());
        assertRetryAfter(locked, 900);
    }

    @Test
    void lockedExistingAndUnknownEmailReturnIdentical429() throws Exception {
        String existing = uniqueEmail();
        String unknown = uniqueEmail();
        String existingIp = uniqueIp();
        String unknownIp = uniqueIp();
        signup(existing, existingIp);
        for (int i = 0; i < 5; i++) {
            login(existing, "wrong-pass", existingIp);
            login(unknown, "wrong-pass", unknownIp);
        }
        MvcResult existingLocked = login(existing, "secret-pass", existingIp);
        MvcResult unknownLocked = login(unknown, "wrong-pass", unknownIp);
        assertEquals(429, existingLocked.getResponse().getStatus());
        assertEquals(429, unknownLocked.getResponse().getStatus());
        assertEquals(canonical(existingLocked), canonical(unknownLocked));
        assertRetryAfter(existingLocked, 900);
        assertRetryAfter(unknownLocked, 900);
        int existingRetry = Integer.parseInt(existingLocked.getResponse().getHeader("Retry-After"));
        int unknownRetry = Integer.parseInt(unknownLocked.getResponse().getHeader("Retry-After"));
        assertTrue(Math.abs(existingRetry - unknownRetry) <= 1);
        assertEquals(headerValues(existingLocked), headerValues(unknownLocked));
        assertEquals(null, existingLocked.getResponse().getHeader("WWW-Authenticate"));
        assertEquals(null, unknownLocked.getResponse().getHeader("WWW-Authenticate"));
        assertFalse(existingLocked.getResponse().getContentAsString().contains(existing));
        assertFalse(unknownLocked.getResponse().getContentAsString().contains(unknown));
        assertFalse(
                existingLocked
                        .getResponse()
                        .getContentAsString()
                        .toLowerCase(Locale.ROOT)
                        .contains("exist"));
    }

    @Test
    void failuresBelowCapStayGeneric401() throws Exception {
        String email = uniqueEmail();
        String ip = uniqueIp();
        signup(email, ip);
        MvcResult wrong = login(email, "wrong-pass", ip);
        MvcResult unknown = login(uniqueEmail(), "wrong-pass", ip);
        assertEquals(401, wrong.getResponse().getStatus());
        assertEquals(401, unknown.getResponse().getStatus());
        assertEquals(canonical(wrong), canonical(unknown));
        assertTrue(wrong.getResponse().getContentAsString().contains("Invalid email or password"));
    }

    @Test
    void successfulLoginResetsOnlyEmailCounter() throws Exception {
        String email = uniqueEmail();
        String other = uniqueEmail();
        String ip = uniqueIp();
        signup(email, ip);
        signup(other, ip);
        for (int i = 0; i < 4; i++) {
            assertEquals(401, login(email, "wrong-pass", ip).getResponse().getStatus());
        }
        assertEquals(200, login(email, "secret-pass", ip).getResponse().getStatus());
        assertEquals(401, login(email, "wrong-pass", ip).getResponse().getStatus());

        String ipLock = uniqueIp();
        for (int i = 0; i < 19; i++) {
            assertEquals(401, login(uniqueEmail(), "wrong-pass", ipLock).getResponse().getStatus());
        }
        assertEquals(200, login(other, "secret-pass", ipLock).getResponse().getStatus());
        assertEquals(401, login(uniqueEmail(), "wrong-pass", ipLock).getResponse().getStatus());
        MvcResult locked = login(uniqueEmail(), "wrong-pass", ipLock);
        assertEquals(429, locked.getResponse().getStatus());
    }

    @Test
    void loginSucceedsAfterLockoutExpires() throws Exception {
        String email = uniqueEmail();
        String ip = uniqueIp();
        try (ConfigurableApplicationContext context =
                RateLimitItSupport.start(
                        Map.of(
                                "voy.security.login-rate-limit.lockout",
                                "2s",
                                "voy.security.login-rate-limit.window",
                                "2s"))) {
            signupOn(context, email, ip);
            for (int i = 0; i < 5; i++) {
                assertEquals(
                        401,
                        RateLimitItSupport.login(context, email, "wrong-pass", ip)
                                .getStatusCodeValue());
            }
            ResponseEntity<String> locked =
                    RateLimitItSupport.login(context, email, "secret-pass", ip);
            assertEquals(429, locked.getStatusCodeValue());
            int retryAfter = Integer.parseInt(locked.getHeaders().getFirst("Retry-After"));
            assertTrue(retryAfter >= 1 && retryAfter <= 2);
            Thread.sleep(2500);
            ResponseEntity<String> after =
                    RateLimitItSupport.login(context, email, "secret-pass", ip);
            assertEquals(200, after.getStatusCodeValue());
        }
    }

    @Test
    void validationAndMissingApiTokenDoNotIncrement() throws Exception {
        String email = uniqueEmail();
        String ip = uniqueIp();
        signup(email, ip);
        mockMvc.perform(
                        post("/v1/auth/login")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnprocessableEntity());
        mockMvc.perform(
                        post("/v1/auth/login")
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized());
        for (int i = 0; i < 5; i++) {
            assertEquals(401, login(email, "wrong-pass", ip).getResponse().getStatus());
        }
        MvcResult locked = login(email, "wrong-pass", ip);
        assertEquals(429, locked.getResponse().getStatus());
        assertRetryAfter(locked, 900);
    }

    @Test
    void disabledLimitRestoresUnlimitedGeneric401() {
        String email = "disabled-" + UUID.randomUUID() + "@voy.test";
        String ip = uniqueIp();
        try (ConfigurableApplicationContext context =
                RateLimitItSupport.start(
                        Map.of("voy.security.login-rate-limit.enabled", "false"))) {
            for (int i = 0; i < 6; i++) {
                assertEquals(
                        401,
                        RateLimitItSupport.login(context, email, "wrong-pass", ip)
                                .getStatusCodeValue());
            }
        }
    }

    @Test
    void lockoutSurvivesNewSpringContextOnSamePostgres() throws Exception {
        String email = uniqueEmail();
        String ip = uniqueIp();
        signup(email, ip);
        for (int i = 0; i < 5; i++) {
            login(email, "wrong-pass", ip);
        }
        assertEquals(429, login(email, "secret-pass", ip).getResponse().getStatus());
        try (ConfigurableApplicationContext restarted = RateLimitItSupport.start(Map.of())) {
            ResponseEntity<String> locked =
                    RateLimitItSupport.login(restarted, email, "secret-pass", ip);
            assertEquals(429, locked.getStatusCodeValue());
            int retryAfter = Integer.parseInt(locked.getHeaders().getFirst("Retry-After"));
            assertTrue(retryAfter >= 840 && retryAfter <= 900);
        }
    }

    @Test
    void clientIpPrefersCfConnectingIpAndIgnoresForwardedFor() throws Exception {
        String lockedIp = uniqueIp();
        String otherIp = uniqueIp();
        for (int i = 0; i < 20; i++) {
            login(uniqueEmail(), "wrong-pass", lockedIp);
        }
        MvcResult locked = login(uniqueEmail(), "wrong-pass", lockedIp);
        assertEquals(429, locked.getResponse().getStatus());

        MvcResult spoofed =
                mockMvc.perform(
                                loginBuilder(uniqueEmail(), "wrong-pass")
                                        .header("CF-Connecting-IP", otherIp)
                                        .header("X-Forwarded-For", lockedIp + ", 198.51.100.9"))
                        .andReturn();
        assertEquals(401, spoofed.getResponse().getStatus());

        MvcResult forwardedOnly =
                mockMvc.perform(
                                loginBuilder(uniqueEmail(), "wrong-pass")
                                        .header("X-Forwarded-For", lockedIp))
                        .andReturn();
        assertEquals(401, forwardedOnly.getResponse().getStatus());
    }

    @Test
    void loginAttemptMigrationHasNoSecrets() throws Exception {
        String sql =
                Files.readString(Path.of("src/main/resources/db/migration/V46__login_attempt.sql"))
                        .toLowerCase(Locale.ROOT);
        assertFalse(sql.contains("password"));
        assertFalse(sql.contains("secret"));
        assertFalse(sql.contains("bcrypt"));
        assertFalse(sql.contains("$2a$"));
        assertTrue(sql.contains("login_attempt"));
        Integer applied =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '46' AND success = TRUE",
                        Integer.class);
        assertEquals(1, applied);
        assertTrue(sql.contains("timestamptz"));
    }

    @Test
    void expiredAttemptRowsArePurgedOnWrite() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('EMAIL', 'stale-lock@voy.test', 5, NOW() - INTERVAL '20 minutes', NOW() - INTERVAL '1 minute')");
        jdbcTemplate.update(
                "INSERT INTO registration.login_attempt "
                        + "(scope, attempt_key, failure_count, window_started_at, locked_until) "
                        + "VALUES ('IP', '198.51.100.77', 3, NOW() - INTERVAL '20 minutes', NULL)");
        String email = uniqueEmail();
        String ip = uniqueIp();
        assertEquals(401, login(email, "wrong-pass", ip).getResponse().getStatus());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE attempt_key IN ('stale-lock@voy.test', '198.51.100.77')",
                        Integer.class));
    }

    @Test
    void resetEmailDoesNotClearActiveLock() throws Exception {
        String email = uniqueEmail();
        String ip = uniqueIp();
        signup(email, ip);
        for (int i = 0; i < 5; i++) {
            login(email, "wrong-pass", ip);
        }
        loginAttemptPort.resetEmail(email);
        Integer remaining =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.login_attempt WHERE scope = 'EMAIL' AND attempt_key = ? AND locked_until > NOW()",
                        Integer.class,
                        email);
        assertEquals(1, remaining);
        assertEquals(429, login(email, "secret-pass", ip).getResponse().getStatus());
    }

    private void signup(String email, String ip) throws Exception {
        mockMvc.perform(
                        post("/v1/users")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                .header("CF-Connecting-IP", ip)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\""
                                                + email
                                                + "\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isCreated());
    }

    private void signupOn(ConfigurableApplicationContext context, String email, String ip) {
        int port = context.getEnvironment().getProperty("local.server.port", Integer.class, 0);
        org.springframework.boot.test.web.client.TestRestTemplate rest =
                new org.springframework.boot.test.web.client.TestRestTemplate();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.add("CF-Connecting-IP", ip);
        ResponseEntity<String> created =
                rest.postForEntity(
                        "http://127.0.0.1:" + port + "/api/registration/v1/users",
                        new org.springframework.http.HttpEntity<>(
                                "{\"email\":\"" + email + "\",\"password\":\"secret-pass\"}",
                                headers),
                        String.class);
        assertEquals(201, created.getStatusCodeValue());
    }

    private MvcResult login(String email, String password, String ip) throws Exception {
        return mockMvc.perform(loginBuilder(email, password).header("CF-Connecting-IP", ip))
                .andReturn();
    }

    private MockHttpServletRequestBuilder loginBuilder(String email, String password) {
        return post("/v1/auth/login")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private void assertRetryAfter(MvcResult result, int lockoutSeconds) {
        String retryAfter = result.getResponse().getHeader("Retry-After");
        assertNotNull(retryAfter);
        int seconds = Integer.parseInt(retryAfter);
        assertTrue(seconds >= Math.max(1, lockoutSeconds - 60));
        assertTrue(seconds <= lockoutSeconds);
        assertEquals(null, result.getResponse().getHeader("WWW-Authenticate"));
    }

    private Map<String, String> headerValues(MvcResult result) {
        Map<String, String> values = new LinkedHashMap<>();
        for (String name : result.getResponse().getHeaderNames()) {
            if ("Date".equalsIgnoreCase(name)
                    || "Retry-After".equalsIgnoreCase(name)
                    || name.toLowerCase(Locale.ROOT).contains("timestamp")) {
                continue;
            }
            values.put(name, result.getResponse().getHeader(name));
        }
        return values;
    }

    private String canonical(MvcResult result) throws Exception {
        JsonNode node = objectMapper.readTree(result.getResponse().getContentAsString());
        ((ObjectNode) node).remove("timestamp");
        return objectMapper.writeValueAsString(node);
    }

    private static String uniqueEmail() {
        return "rl-" + UUID.randomUUID() + "@voy.test";
    }

    private static String uniqueIp() {
        int n = Math.abs(UUID.randomUUID().hashCode());
        return "203.0." + ((n >> 8) & 0xff) + "." + (n & 0xff);
    }
}
