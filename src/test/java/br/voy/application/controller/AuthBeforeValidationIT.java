package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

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
class AuthBeforeValidationIT {

    private static final String API_TOKEN = "test-api-access-token";
    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";
    private static final String ADMIN_EMAIL = "admin@voy.test";
    private static final String ADMIN_PASSWORD = "Admin1!pass";
    private static final String USER_PASSWORD = "Secret1!";
    private static final String CURATOR_PASSWORD = "Curator1!";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void clearAttempts() {
        jdbcTemplate.update("DELETE FROM registration.login_attempt");
    }

    @Test
    void unauthenticatedInvalidBodiesReturn401() throws Exception {
        assertEquals(401, status(postJson("/v1/admin/curators", "{}", null, true)));
        assertEquals(401, status(postJson("/v1/curators/places", "{}", null, true)));
        assertEquals(
                401,
                status(putJson("/v1/curators/places/1/tripadvisor-mapping", "{}", null, true)));
    }

    @Test
    void invalidJwtWithInvalidBodyReturns401() throws Exception {
        Long userId = insertUser();
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/admin/curators",
                                "{}",
                                jwt(
                                        userId,
                                        Instant.now().minusSeconds(7200),
                                        Instant.now().minusSeconds(3600),
                                        "voy-ms-registration",
                                        "voy-app",
                                        HMAC_SECRET,
                                        true),
                                true)));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/curators/places",
                                "{}",
                                jwt(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "voy-ms-registration",
                                        "voy-app",
                                        "fedcba9876543210fedcba9876543210",
                                        true),
                                true)));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/admin/curators",
                                "{}",
                                jwt(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "voy-ms-registration",
                                        "voy-app",
                                        HMAC_SECRET,
                                        false),
                                true)));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/curators/places",
                                "{}",
                                jwt(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "other-issuer",
                                        "voy-app",
                                        HMAC_SECRET,
                                        true),
                                true)));
        assertEquals(
                401,
                status(
                        putJson(
                                "/v1/curators/places/1/tripadvisor-mapping",
                                "{}",
                                jwt(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "voy-ms-registration",
                                        "other-app",
                                        HMAC_SECRET,
                                        true),
                                true)));
        assertEquals(401, status(postJson("/v1/admin/curators", "{}", "not-a-jwt", true)));
        assertEquals(401, status(postJson("/v1/curators/places", "{}", "   ", true)));
    }

    @Test
    void unauthenticated401BodyMatchesValidPayload401() throws Exception {
        MvcResult invalid = postJson("/v1/admin/curators", "{}", null, true);
        MvcResult valid =
                postJson(
                        "/v1/admin/curators",
                        "{\"name\":\"Ada\",\"email\":\"ada@voy.test\",\"password\":\"Curator1!\"}",
                        null,
                        true);
        assertEquals(401, status(invalid));
        assertEquals(401, status(valid));
        assertEquals(canonical(body(invalid)), canonical(body(valid)));
        JsonNode payload = objectMapper.readTree(body(invalid));
        assertEquals("Missing or invalid user token", payload.get("message").asText());
        assertFalse(payload.has("errors") && payload.get("errors").size() > 0);
    }

    @Test
    void listAndDedupWithoutJwtReturn401() throws Exception {
        assertEquals(401, status(getJson("/v1/curators/places", null, true)));
        assertEquals(401, status(postJson("/v1/admin/places/dedup/1/resolve", "{}", null, true)));
    }

    @Test
    void authenticatedInvalidBodiesKeepValidationStatus() throws Exception {
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String curatorEmail = uniqueEmail();
        createCurator(adminToken, curatorEmail);
        String curatorToken = login(curatorEmail, CURATOR_PASSWORD);

        assertEquals(422, status(postJson("/v1/admin/curators", "{}", adminToken, true)));
        assertEquals(422, status(postJson("/v1/curators/places", "{}", curatorToken, true)));
        assertEquals(
                422,
                status(
                        putJson(
                                "/v1/curators/places/1/tripadvisor-mapping",
                                "{}",
                                curatorToken,
                                true)));
        assertEquals(
                400, status(postJson("/v1/admin/places/dedup/1/resolve", "{}", adminToken, true)));
    }

    @Test
    void publicLoginAndSignupInvalidBodiesStay422() throws Exception {
        assertEquals(422, status(postJson("/v1/auth/login", "{}", null, true)));
        assertEquals(422, status(postJson("/v1/users", "{}", null, true)));
    }

    @Test
    void missingApiTokenBeatsUserAuthAndValidation() throws Exception {
        MvcResult result = postJson("/v1/admin/curators", "{}", null, false);
        assertEquals(401, status(result));
        assertEquals(
                "Missing or invalid API access token",
                objectMapper.readTree(body(result)).get("message").asText());
    }

    @Test
    void wrongRoleInvalidBodyKeepsValidationStatus() throws Exception {
        String userEmail = uniqueEmail();
        signup(userEmail);
        String userToken = login(userEmail, USER_PASSWORD);
        String adminToken = login(ADMIN_EMAIL, ADMIN_PASSWORD);
        String curatorEmail = uniqueEmail();
        createCurator(adminToken, curatorEmail);
        String curatorToken = login(curatorEmail, CURATOR_PASSWORD);

        assertEquals(422, status(postJson("/v1/admin/curators", "{}", userToken, true)));
        assertEquals(422, status(postJson("/v1/curators/places", "{}", userToken, true)));
        assertEquals(
                422,
                status(
                        putJson(
                                "/v1/curators/places/1/tripadvisor-mapping",
                                "{}",
                                userToken,
                                true)));
        assertEquals(
                400, status(postJson("/v1/admin/places/dedup/1/resolve", "{}", userToken, true)));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/admin/curators",
                                "{\"name\":\"Ada\",\"email\":\""
                                        + uniqueEmail()
                                        + "\",\"password\":\"Curator1!\"}",
                                userToken,
                                true)));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/curators/places",
                                "{\"name\":\"Cafe\",\"latitude\":-29.37,\"longitude\":-50.87}",
                                userToken,
                                true)));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/admin/places/dedup/1/resolve",
                                "{\"decision\":\"MERGE\"}",
                                curatorToken,
                                true)));
    }

    @Test
    void publicPlaceReadsStayOpenWithoutUserJwt() throws Exception {
        MvcResult nearby =
                mockMvc.perform(
                                get("/v1/places")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764"))
                        .andReturn();
        MvcResult recommendations =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764"))
                        .andReturn();
        MvcResult search =
                mockMvc.perform(
                                post("/v1/places/search")
                                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN)
                                        .param("place", "cafe")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764"))
                        .andReturn();
        assertNotEquals(401, status(nearby));
        assertNotEquals(401, status(recommendations));
        assertNotEquals(401, status(search));
    }

    private void signup(String email) throws Exception {
        assertEquals(
                201,
                status(
                        postJson(
                                "/v1/users",
                                "{\"email\":\""
                                        + email
                                        + "\",\"password\":\""
                                        + USER_PASSWORD
                                        + "\"}",
                                null,
                                true)));
    }

    private void createCurator(String adminToken, String email) throws Exception {
        assertEquals(
                201,
                status(
                        postJson(
                                "/v1/admin/curators",
                                "{\"name\":\"Ada\",\"email\":\""
                                        + email
                                        + "\",\"password\":\""
                                        + CURATOR_PASSWORD
                                        + "\"}",
                                adminToken,
                                true)));
    }

    private String login(String email, String password) throws Exception {
        MvcResult result =
                postJson(
                        "/v1/auth/login",
                        "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                        null,
                        true);
        assertEquals(200, status(result));
        return objectMapper.readTree(body(result)).get("token").asText();
    }

    private Long insertUser() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 9);
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.\"user\" "
                        + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                        + "VALUES ('Ana', 'Silva', ?, TIMESTAMP '1990-01-01', 'MALE', 'SINGLE', 'City', 'RS', ?, 'Guide') "
                        + "RETURNING id",
                Long.class,
                "54" + suffix,
                suffix + "12");
    }

    private MvcResult postJson(String path, String json, String userToken, boolean apiToken)
            throws Exception {
        return perform(post(path), json, userToken, apiToken);
    }

    private MvcResult putJson(String path, String json, String userToken, boolean apiToken)
            throws Exception {
        return perform(put(path), json, userToken, apiToken);
    }

    private MvcResult getJson(String path, String userToken, boolean apiToken) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        if (apiToken) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN);
        }
        if (userToken != null) {
            builder.header("X-User-Token", userToken);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private MvcResult perform(
            MockHttpServletRequestBuilder builder, String json, String userToken, boolean apiToken)
            throws Exception {
        builder.contentType(MediaType.APPLICATION_JSON).content(json);
        if (apiToken) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + API_TOKEN);
        }
        if (userToken != null) {
            builder.header("X-User-Token", userToken);
        }
        return mockMvc.perform(builder).andReturn();
    }

    private String jwt(
            Long userId,
            Instant issuedAt,
            Instant expiresAt,
            String issuer,
            String audience,
            String secret,
            boolean includeExp)
            throws Exception {
        JWTClaimsSet.Builder claims =
                new JWTClaimsSet.Builder()
                        .claim("userId", userId)
                        .issuer(issuer)
                        .audience(audience)
                        .issueTime(Date.from(issuedAt));
        if (includeExp) {
            claims.expirationTime(Date.from(expiresAt));
        }
        SignedJWT signed = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims.build());
        signed.sign(new MACSigner(secret.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return signed.serialize();
    }

    private int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    private String body(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString();
    }

    private String canonical(String json) throws Exception {
        JsonNode node = objectMapper.readTree(json);
        ((ObjectNode) node).remove("timestamp");
        return objectMapper.writeValueAsString(node);
    }

    private static String uniqueEmail() {
        return "u-" + UUID.randomUUID() + "@voy.test";
    }
}
