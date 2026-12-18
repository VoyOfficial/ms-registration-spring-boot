package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Shared acceptance steps so the API-token run does not copy the assertions. */
final class AuthAcceptance {

    static final String SECRET = "voy-jwt-hmac-secret-test-32bytes";

    static final String ADMIN_EMAIL = "admin@voy.test";

    static final String ADMIN_PASSWORD = "admin-initial-password";

    private final MockMvc mockMvc;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final String apiToken;

    AuthAcceptance(MockMvc mockMvc, JdbcTemplate jdbc, ObjectMapper objectMapper, String apiToken) {
        this.mockMvc = mockMvc;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.apiToken = apiToken;
    }

    void validLoginReturnsTokenWithClaims() throws Exception {
        String email = uniqueEmail();
        signup(email, "secret-pass");
        MvcResult result = login(email, "secret-pass");
        assertEquals(200, result.getResponse().getStatus());
        String token =
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .get("token")
                        .asText();
        SignedJWT jwt = SignedJWT.parse(token);
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        Long userId =
                jdbc.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?", Long.class, email);
        assertEquals(userId, claims.getLongClaim("userId"));
        assertEquals("voy-ms-registration", claims.getIssuer());
        assertEquals("voy-app", claims.getAudience().get(0));
        assertNotNull(claims.getIssueTime());
        assertNotNull(claims.getExpirationTime());
        assertTrue(claims.getExpirationTime().after(claims.getIssueTime()));
        assertFalse(token.contains(email));
        assertFalse(token.contains("secret-pass"));
    }

    void wrongPasswordAndUnknownEmailReturnIdentical401() throws Exception {
        String email = uniqueEmail();
        signup(email, "secret-pass");
        jdbc.update("INSERT INTO registration.\"user\" (email) VALUES (?)", "no-hash-" + email);

        MvcResult wrongResult = login(email, "wrong-pass");
        MvcResult unknownResult = login("missing-" + email, "wrong-pass");
        MvcResult noHashResult = login("no-hash-" + email, "wrong-pass");
        assertEquals(401, wrongResult.getResponse().getStatus());
        assertEquals(401, unknownResult.getResponse().getStatus());
        assertEquals(401, noHashResult.getResponse().getStatus());

        String wrong = body(wrongResult);
        assertEquals(canonical(wrong), canonical(body(unknownResult)));
        assertEquals(canonical(wrong), canonical(body(noHashResult)));
        assertTrue(canonical(wrong).contains("Invalid email or password"));
        assertFalse(wrong.contains(email));
        assertFalse(wrong.contains("wrong-pass"));
    }

    void invalidLoginAndSignupBodiesReturn422() throws Exception {
        assertEquals(422, status(postJson("/v1/auth/login", "{}")));
        assertEquals(
                422,
                status(
                        postJson(
                                "/v1/auth/login",
                                "{\"email\":\"not-an-email\",\"password\":\"x\"}")));
        assertEquals(422, status(postJson("/v1/users", "{}")));
        assertEquals(422, status(postJson("/v1/admin/curators", "{\"name\":\"A\"}")));
    }

    void rejectedTokensReturn401() throws Exception {
        String email = uniqueEmail();
        signup(email, "secret-pass");
        Long userId =
                jdbc.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?", Long.class, email);
        String place = placeJson("Rejected Cafe");
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/curators/places",
                                place,
                                token(
                                        userId,
                                        Instant.now().minusSeconds(7200),
                                        Instant.now().minusSeconds(3600),
                                        "voy-ms-registration",
                                        "voy-app",
                                        SECRET))));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/curators/places",
                                place,
                                token(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "voy-ms-registration",
                                        "voy-app",
                                        "fedcba9876543210fedcba9876543210"))));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/curators/places",
                                place,
                                token(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "other-issuer",
                                        "voy-app",
                                        SECRET))));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/curators/places",
                                place,
                                token(
                                        userId,
                                        Instant.now().minusSeconds(60),
                                        Instant.now().plusSeconds(3600),
                                        "voy-ms-registration",
                                        "other-app",
                                        SECRET))));
        assertEquals(401, status(postJson("/v1/curators/places", place, tokenWithoutExp(userId))));
    }

    void curatorPlaceAccessFollowsRoleAndActiveFlag() throws Exception {
        String curatorEmail = uniqueEmail();
        String userEmail = uniqueEmail();
        String adminToken = adminToken();
        long curatorId = createCurator(adminToken, "Ada", curatorEmail, "curator-secret");
        signup(userEmail, "secret-pass");
        String curatorToken = tokenOf(login(curatorEmail, "curator-secret"));
        String userToken = tokenOf(login(userEmail, "secret-pass"));

        assertEquals(
                201,
                status(postJson("/v1/curators/places", placeJson("Active Cafe"), curatorToken)));
        assertEquals(
                403, status(postJson("/v1/curators/places", placeJson("User Cafe"), userToken)));
        assertEquals(401, status(postJson("/v1/curators/places", placeJson("Anon Cafe"), null)));

        jdbc.update("UPDATE registration.curator SET active = FALSE WHERE user_id = ?", curatorId);
        assertEquals(200, login(curatorEmail, "curator-secret").getResponse().getStatus());
        assertEquals(
                403,
                status(postJson("/v1/curators/places", placeJson("Inactive Cafe"), curatorToken)));
    }

    void adminCreatesCuratorAtomically() throws Exception {
        String adminToken = adminToken();
        String email = uniqueEmail();
        MvcResult created =
                postJson(
                        "/v1/admin/curators",
                        curatorJson("Ada", email, "curator-secret"),
                        adminToken);
        assertEquals(201, created.getResponse().getStatus());
        long id =
                objectMapper
                        .readTree(created.getResponse().getContentAsString())
                        .get("id")
                        .asLong();
        assertFalse(created.getResponse().getContentAsString().contains("curator-secret"));
        assertEquals(
                1,
                count(
                        "SELECT COUNT(*) FROM registration.\"user\" WHERE id = ? AND email = ?",
                        id,
                        email));
        assertEquals(
                1,
                count(
                        "SELECT COUNT(*) FROM registration.user_role ur JOIN registration.role r ON r.id = ur.role_id WHERE ur.user_id = ? AND r.name = 'CURATOR'",
                        id));
        assertEquals(
                1,
                count(
                        "SELECT COUNT(*) FROM registration.curator WHERE user_id = ? AND active = TRUE",
                        id));
        String hash =
                jdbc.queryForObject(
                        "SELECT password_hash FROM registration.\"user\" WHERE id = ?",
                        String.class,
                        id);
        assertTrue(hash.startsWith("$2a$12$"));
        assertNotEquals("curator-secret", hash);

        assertEquals(
                409,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Ada", email, "curator-secret"),
                                adminToken)));
        assertEquals(1, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        String userEmail = uniqueEmail();
        signup(userEmail, "secret-pass");
        String userToken = tokenOf(login(userEmail, "secret-pass"));
        String curatorToken = tokenOf(login(email, "curator-secret"));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Bea", uniqueEmail(), "curator-secret"),
                                userToken)));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Bea", uniqueEmail(), "curator-secret"),
                                curatorToken)));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Bea", uniqueEmail(), "curator-secret"),
                                null)));

        String rolledBack = uniqueEmail();
        jdbc.execute("DROP TRIGGER IF EXISTS fail_curator_insert ON registration.curator");
        jdbc.execute(
                "CREATE OR REPLACE FUNCTION registration.fail_curator_insert() RETURNS trigger LANGUAGE plpgsql AS $fn$ BEGIN RAISE EXCEPTION 'forced curator failure'; END $fn$");
        jdbc.execute(
                "CREATE TRIGGER fail_curator_insert BEFORE INSERT ON registration.curator FOR EACH ROW EXECUTE FUNCTION registration.fail_curator_insert()");
        try {
            try {
                int failed =
                        status(
                                postJson(
                                        "/v1/admin/curators",
                                        curatorJson("Cia", rolledBack, "curator-secret"),
                                        adminToken));
                assertTrue(failed >= 500);
            } catch (Exception requestFailed) {
                assertFalse(
                        requestFailed.getMessage() != null
                                && requestFailed.getMessage().contains(rolledBack));
            }
            assertEquals(
                    0,
                    count(
                            "SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?",
                            rolledBack));
        } finally {
            jdbc.execute("DROP TRIGGER IF EXISTS fail_curator_insert ON registration.curator");
            jdbc.execute("DROP FUNCTION IF EXISTS registration.fail_curator_insert()");
        }
    }

    void publicSignupCannotSetRole() throws Exception {
        String email = uniqueEmail();
        MvcResult rejected =
                postJson(
                        "/v1/users",
                        "{\"email\":\""
                                + email
                                + "\",\"password\":\"secret-pass\",\"role\":\"ADMIN\"}");
        assertEquals(422, rejected.getResponse().getStatus());
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        signup(email, "secret-pass");
        assertEquals(
                1,
                count(
                        "SELECT COUNT(*) FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "JOIN registration.\"user\" u ON u.id = ur.user_id "
                                + "WHERE u.email = ? AND r.name = 'USER'",
                        email));
        assertEquals(
                0,
                count(
                        "SELECT COUNT(*) FROM registration.user_role ur "
                                + "JOIN registration.role r ON r.id = ur.role_id "
                                + "JOIN registration.\"user\" u ON u.id = ur.user_id "
                                + "WHERE u.email = ? AND r.name <> 'USER'",
                        email));
    }

    void passwordsAreStoredAsBcrypt() throws Exception {
        String email = uniqueEmail();
        signup(email, "secret-pass");
        String hash =
                jdbc.queryForObject(
                        "SELECT password_hash FROM registration.\"user\" WHERE email = ?",
                        String.class,
                        email);
        assertTrue(hash.startsWith("$2a$12$"));
        assertNotEquals("secret-pass", hash);
        assertFalse(hash.contains("secret-pass"));
    }

    private String adminToken() throws Exception {
        return tokenOf(login(ADMIN_EMAIL, ADMIN_PASSWORD));
    }

    private long createCurator(String adminToken, String name, String email, String password)
            throws Exception {
        MvcResult result =
                postJson("/v1/admin/curators", curatorJson(name, email, password), adminToken);
        assertEquals(201, result.getResponse().getStatus());
        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void signup(String email, String password) throws Exception {
        assertEquals(
                201,
                status(
                        postJson(
                                "/v1/users",
                                "{\"email\":\""
                                        + email
                                        + "\",\"password\":\""
                                        + password
                                        + "\"}")));
    }

    private MvcResult login(String email, String password) throws Exception {
        return postJson(
                "/v1/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
    }

    private String tokenOf(MvcResult result) throws Exception {
        assertEquals(200, result.getResponse().getStatus());
        return objectMapper
                .readTree(result.getResponse().getContentAsString())
                .get("token")
                .asText();
    }

    private MvcResult postJson(String path, String json) throws Exception {
        return postJson(path, json, null);
    }

    private MvcResult postJson(String path, String json, String userToken) throws Exception {
        MockHttpServletRequestBuilder builder =
                post(path).contentType(MediaType.APPLICATION_JSON).content(json);
        if (apiToken != null) {
            builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + apiToken);
        }
        if (userToken != null) {
            builder.header("X-User-Token", userToken);
        }
        return mockMvc.perform(builder).andReturn();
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

    private int count(String sql, Object... args) {
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count == null ? 0 : count;
    }

    private String placeJson(String name) {
        return "{\"name\":\"" + name + "\",\"latitude\":-29.37,\"longitude\":-50.87}";
    }

    private String curatorJson(String name, String email, String password) {
        return "{\"name\":\""
                + name
                + "\",\"email\":\""
                + email
                + "\",\"password\":\""
                + password
                + "\"}";
    }

    private String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@voy.test";
    }

    private String token(
            Long userId,
            Instant issuedAt,
            Instant expiresAt,
            String issuer,
            String audience,
            String secret)
            throws Exception {
        SignedJWT signed =
                new SignedJWT(
                        new JWSHeader(JWSAlgorithm.HS256),
                        new JWTClaimsSet.Builder()
                                .claim("userId", userId)
                                .issuer(issuer)
                                .audience(audience)
                                .issueTime(Date.from(issuedAt))
                                .expirationTime(Date.from(expiresAt))
                                .build());
        signed.sign(new MACSigner(secret.getBytes(StandardCharsets.UTF_8)));
        return signed.serialize();
    }

    private String tokenWithoutExp(Long userId) throws Exception {
        SignedJWT signed =
                new SignedJWT(
                        new JWSHeader(JWSAlgorithm.HS256),
                        new JWTClaimsSet.Builder()
                                .claim("userId", userId)
                                .issuer("voy-ms-registration")
                                .audience("voy-app")
                                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                                .build());
        signed.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        return signed.serialize();
    }
}
