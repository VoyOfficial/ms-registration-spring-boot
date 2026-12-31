package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import br.voy.domain.ports.PasswordHasher;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

final class AuthAcceptance {

    static final String SECRET = "voy-jwt-hmac-secret-test-32bytes";

    static final String ADMIN_EMAIL = "admin@voy.test";

    static final String ADMIN_PASSWORD = "Admin1!pass";

    static final String USER_PASSWORD = "Secret1!";

    static final String CURATOR_PASSWORD = "Curator1!";

    private final MockMvc mockMvc;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final String apiToken;
    private final PasswordHasher passwordHasher;

    AuthAcceptance(
            MockMvc mockMvc,
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            String apiToken,
            PasswordHasher passwordHasher) {
        this.mockMvc = mockMvc;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.apiToken = apiToken;
        this.passwordHasher = passwordHasher;
    }

    void validLoginReturnsTokenWithClaims() throws Exception {
        String email = uniqueEmail();
        signup(email, USER_PASSWORD);
        MvcResult result = login(email, USER_PASSWORD);
        assertEquals(200, result.getResponse().getStatus());
        assertLoginSuccessOmitsResponseUserToken(result);
        String token =
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .get("token")
                        .asText();
        assertFalse(token.isBlank());
        SignedJWT jwt = SignedJWT.parse(token);
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        Long userId =
                jdbc.queryForObject(
                        "SELECT id FROM registration.\"user\" WHERE email = ?", Long.class, email);
        assertEquals(JWSAlgorithm.HS256, jwt.getHeader().getAlgorithm());
        assertTrue(jwt.verify(new MACVerifier(SECRET.getBytes(StandardCharsets.UTF_8))));
        assertEquals(userId, claims.getLongClaim("userId"));
        assertEquals("voy-ms-registration", claims.getIssuer());
        assertEquals("voy-app", claims.getAudience().get(0));
        assertNotNull(claims.getIssueTime());
        assertNotNull(claims.getExpirationTime());
        long ttlMillis = claims.getExpirationTime().getTime() - claims.getIssueTime().getTime();
        assertEquals(3_600_000L, ttlMillis);
        assertFalse(claims.getClaims().containsKey("email"));
        assertFalse(claims.getClaims().containsKey("role"));
        assertFalse(claims.getClaims().containsKey("password"));
        assertFalse(token.contains(email));
        assertFalse(token.contains(USER_PASSWORD));
    }

    void wrongPasswordAndUnknownEmailReturnIdentical401() throws Exception {
        String email = uniqueEmail();
        signup(email, USER_PASSWORD);
        jdbc.update("INSERT INTO registration.\"user\" (email) VALUES (?)", "no-hash-" + email);
        int usersBefore = count("SELECT COUNT(*) FROM registration.\"user\"");

        MvcResult wrongResult = login(email, "wrong-pass");
        MvcResult unknownResult = login("missing-" + email, "wrong-pass");
        MvcResult noHashResult = login("no-hash-" + email, "wrong-pass");
        assertEquals(usersBefore, count("SELECT COUNT(*) FROM registration.\"user\""));
        assertEquals(401, wrongResult.getResponse().getStatus());
        assertEquals(401, unknownResult.getResponse().getStatus());
        assertEquals(401, noHashResult.getResponse().getStatus());

        String wrong = body(wrongResult);
        assertEquals(canonical(wrong), canonical(body(unknownResult)));
        assertEquals(canonical(wrong), canonical(body(noHashResult)));
        assertTrue(canonical(wrong).contains("Invalid email or password"));
        assertFalse(wrong.contains(email));
        assertFalse(wrong.contains("wrong-pass"));
        assertLoginFailureOmitsToken(wrongResult);
        assertLoginFailureOmitsToken(unknownResult);
        assertLoginFailureOmitsToken(noHashResult);
    }

    void legacyWeakPasswordStillLogsIn() throws Exception {
        String email = uniqueEmail();
        String password = "legacy-weak";
        jdbc.update(
                "INSERT INTO registration.\"user\" (email, password_hash) VALUES (?, ?)",
                email,
                passwordHasher.hash(password));
        assertEquals(200, login(email, password).getResponse().getStatus());
    }

    void weakPasswordsReturn422WithTheFailedRule() throws Exception {
        String email = uniqueEmail();
        MvcResult shortPassword =
                postJson("/v1/users", "{\"email\":\"" + email + "\",\"password\":\"Aa1!aaa\"}");
        assertEquals(422, shortPassword.getResponse().getStatus());
        assertTrue(body(shortPassword).contains("Password must be at least 8 characters"));
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        MvcResult missingUpper =
                postJson("/v1/users", "{\"email\":\"" + email + "\",\"password\":\"secret1!\"}");
        assertEquals(422, missingUpper.getResponse().getStatus());
        assertTrue(
                body(missingUpper).contains("Password must contain at least 1 uppercase letter"));
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        MvcResult missingLower =
                postJson("/v1/users", "{\"email\":\"" + email + "\",\"password\":\"SECRET1!\"}");
        assertEquals(422, missingLower.getResponse().getStatus());
        assertTrue(
                body(missingLower).contains("Password must contain at least 1 lowercase letter"));
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        MvcResult tooLong =
                postJson(
                        "/v1/users",
                        "{\"email\":\""
                                + email
                                + "\",\"password\":\"Aa1!"
                                + "b".repeat(69)
                                + "\"}");
        assertEquals(422, tooLong.getResponse().getStatus());
        assertTrue(body(tooLong).contains("Password must be at most 72 bytes"));
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        String adminToken = adminToken();
        String curatorDigitEmail = uniqueEmail();
        MvcResult curatorMissingDigit =
                postJson(
                        "/v1/admin/curators",
                        curatorJson("Ada", curatorDigitEmail, "Curator!!"),
                        adminToken);
        assertEquals(422, curatorMissingDigit.getResponse().getStatus());
        assertTrue(body(curatorMissingDigit).contains("Password must contain at least 1 digit"));
        assertEquals(
                0,
                count(
                        "SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?",
                        curatorDigitEmail));

        String curatorSpecialEmail = uniqueEmail();
        MvcResult curatorMissingSpecial =
                postJson(
                        "/v1/admin/curators",
                        curatorJson("Ada", curatorSpecialEmail, "Curator12"),
                        adminToken);
        assertEquals(422, curatorMissingSpecial.getResponse().getStatus());
        assertTrue(
                body(curatorMissingSpecial)
                        .contains("Password must contain at least 1 special character"));
        assertEquals(
                0,
                count(
                        "SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?",
                        curatorSpecialEmail));
    }

    void invalidLoginAndSignupBodiesReturn422() throws Exception {
        MvcResult emptyLogin = postJson("/v1/auth/login", "{}");
        assertEquals(422, status(emptyLogin));
        assertLoginFailureOmitsToken(emptyLogin);
        MvcResult malformedLogin =
                postJson("/v1/auth/login", "{\"email\":\"not-an-email\",\"password\":\"x\"}");
        assertEquals(422, status(malformedLogin));
        assertLoginFailureOmitsToken(malformedLogin);
        assertEquals(422, status(postJson("/v1/users", "{}")));
        assertEquals(422, status(postJson("/v1/admin/curators", "{\"name\":\"A\"}")));
    }

    void rejectedTokensReturn401() throws Exception {
        String email = uniqueEmail();
        signup(email, USER_PASSWORD);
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
        long curatorId = createCurator(adminToken, "Ada", curatorEmail, CURATOR_PASSWORD);
        signup(userEmail, USER_PASSWORD);
        MvcResult curatorLogin = login(curatorEmail, CURATOR_PASSWORD);
        MvcResult userLogin = login(userEmail, USER_PASSWORD);
        assertLoginSuccessOmitsResponseUserToken(curatorLogin);
        assertLoginSuccessOmitsResponseUserToken(userLogin);
        String curatorToken = tokenOf(curatorLogin);
        String userToken = tokenOf(userLogin);

        assertEquals(
                201,
                status(postJson("/v1/curators/places", placeJson("Active Cafe"), curatorToken)));
        assertEquals(
                403, status(postJson("/v1/curators/places", placeJson("User Cafe"), userToken)));
        assertEquals(401, status(postJson("/v1/curators/places", placeJson("Anon Cafe"), null)));

        jdbc.update("UPDATE registration.curator SET active = FALSE WHERE user_id = ?", curatorId);
        assertEquals(200, login(curatorEmail, CURATOR_PASSWORD).getResponse().getStatus());
        assertEquals(
                403,
                status(postJson("/v1/curators/places", placeJson("Inactive Cafe"), curatorToken)));
    }

    void invalidCuratorPlaceBodiesReturn422() throws Exception {
        String curatorEmail = uniqueEmail();
        String adminToken = adminToken();
        createCurator(adminToken, "Ada", curatorEmail, CURATOR_PASSWORD);
        String curatorToken = tokenOf(login(curatorEmail, CURATOR_PASSWORD));
        assertEquals(422, status(postJson("/v1/curators/places", "{}", curatorToken)));
        assertEquals(
                422,
                status(
                        postJson(
                                "/v1/curators/places",
                                "{\"name\":\"\",\"latitude\":-29.37,\"longitude\":-50.87}",
                                curatorToken)));
    }

    void adminCreatesCuratorAtomically() throws Exception {
        String adminToken = adminToken();
        String email = uniqueEmail();
        MvcResult created =
                postJson(
                        "/v1/admin/curators",
                        curatorJson("Ada", email, CURATOR_PASSWORD),
                        adminToken);
        assertEquals(201, created.getResponse().getStatus());
        long id =
                objectMapper
                        .readTree(created.getResponse().getContentAsString())
                        .get("id")
                        .asLong();
        assertFalse(created.getResponse().getContentAsString().contains(CURATOR_PASSWORD));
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
        assertNotEquals(CURATOR_PASSWORD, hash);

        assertEquals(
                409,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Ada", email, CURATOR_PASSWORD),
                                adminToken)));
        assertEquals(1, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        String userEmail = uniqueEmail();
        signup(userEmail, USER_PASSWORD);
        String userToken = tokenOf(login(userEmail, USER_PASSWORD));
        String curatorToken = tokenOf(login(email, CURATOR_PASSWORD));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Bea", uniqueEmail(), CURATOR_PASSWORD),
                                userToken)));
        assertEquals(
                403,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Bea", uniqueEmail(), CURATOR_PASSWORD),
                                curatorToken)));
        assertEquals(
                401,
                status(
                        postJson(
                                "/v1/admin/curators",
                                curatorJson("Bea", uniqueEmail(), CURATOR_PASSWORD),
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
                                        curatorJson("Cia", rolledBack, CURATOR_PASSWORD),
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
                                + "\",\"password\":\""
                                + USER_PASSWORD
                                + "\",\"role\":\"ADMIN\"}");
        assertEquals(422, rejected.getResponse().getStatus());
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));

        signup(email, USER_PASSWORD);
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

    void publicSignupCannotSetRoles() throws Exception {
        String email = uniqueEmail();
        MvcResult rejected =
                postJson(
                        "/v1/users",
                        "{\"email\":\""
                                + email
                                + "\",\"password\":\""
                                + USER_PASSWORD
                                + "\",\"roles\":[\"ADMIN\"]}");
        assertEquals(422, rejected.getResponse().getStatus());
        assertEquals(0, count("SELECT COUNT(*) FROM registration.\"user\" WHERE email = ?", email));
    }

    void passwordsAreStoredAsBcrypt() throws Exception {
        String email = uniqueEmail();
        signup(email, USER_PASSWORD);
        String hash =
                jdbc.queryForObject(
                        "SELECT password_hash FROM registration.\"user\" WHERE email = ?",
                        String.class,
                        email);
        assertTrue(hash.startsWith("$2a$12$"));
        assertNotEquals(USER_PASSWORD, hash);
        assertFalse(hash.contains(USER_PASSWORD));
    }

    void personalDataStaysOutOfLogsErrorsAndToken() throws Exception {
        String email = uniqueEmail();
        String password = USER_PASSWORD;
        String phone = "5595980451966";
        String cpf = uniqueCpf();
        Logger root = (Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        root.addAppender(appender);
        try {
            MvcResult created =
                    postJson(
                            "/v1/users",
                            "{\"email\":\""
                                    + email
                                    + "\",\"password\":\""
                                    + password
                                    + "\",\"phone\":\""
                                    + phone
                                    + "\",\"cpf\":\""
                                    + cpf
                                    + "\"}");
            assertEquals(201, created.getResponse().getStatus());
            MvcResult duplicate =
                    postJson(
                            "/v1/users",
                            "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}");
            assertEquals(409, duplicate.getResponse().getStatus());
            MvcResult failedLogin = login(email, "wrong-pass");
            assertEquals(401, failedLogin.getResponse().getStatus());
            String token = tokenOf(login(email, password));
            String logs =
                    appender.list.stream()
                            .map(ILoggingEvent::getFormattedMessage)
                            .collect(Collectors.joining("\n"));
            assertFalse(logs.contains(email));
            assertFalse(logs.contains(password));
            assertFalse(logs.contains(phone));
            assertFalse(logs.contains(cpf));
            assertFalse(body(duplicate).contains(email));
            assertFalse(body(duplicate).contains(password));
            assertFalse(body(failedLogin).contains(email));
            assertFalse(body(failedLogin).contains(password));
            assertFalse(token.contains(email));
            assertFalse(token.contains(password));
            assertFalse(token.contains(phone));
            assertFalse(token.contains(cpf));
        } finally {
            root.detachAppender(appender);
        }
    }

    void migrationsStartAtV23WithoutSecrets() throws Exception {
        List<String> versions =
                jdbc.query(
                        "SELECT version FROM flyway_schema_history WHERE success = TRUE AND version IS NOT NULL ORDER BY installed_rank",
                        (rs, row) -> rs.getString(1));
        assertTrue(versions.contains("22"));
        assertTrue(versions.contains("23"));
        assertTrue(versions.contains("24"));
        assertTrue(versions.contains("25"));
        assertTrue(versions.contains("26"));
        assertTrue(versions.contains("32"));
        assertTrue(versions.contains("34"));
        assertTrue(versions.contains("35"));
        assertTrue(versions.contains("36"));
        assertTrue(versions.contains("37"));
        assertTrue(versions.contains("38"));
        assertTrue(versions.contains("39"));
        assertTrue(versions.contains("40"));
        assertTrue(versions.contains("41"));
        assertTrue(versions.contains("42"));
        assertTrue(versions.contains("43"));
        assertTrue(versions.contains("44"));
        assertTrue(versions.contains("45"));
        assertTrue(versions.contains("46"));
        assertEquals("46", versions.get(versions.size() - 1));
        for (String file :
                List.of("V23__user_credentials.sql", "V24__roles.sql", "V25__curator.sql")) {
            String sql =
                    Files.readString(Path.of("src/main/resources/db/migration").resolve(file))
                            .toLowerCase(Locale.ROOT)
                            .replace("password_hash", "");
            assertFalse(sql.contains("password"));
            assertFalse(sql.contains("bcrypt"));
            assertFalse(sql.contains("$2a$"));
            assertFalse(sql.contains("admin_initial"));
            assertFalse(sql.contains("insert into registration.\"user\""));
        }
    }

    private String uniqueCpf() {
        int[] digits = new int[11];
        long seed = UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE;
        for (int i = 0; i < 9; i++) {
            digits[i] = (int) (seed % 10);
            seed = seed / 10 + i + 1;
        }
        if (digits[0] == digits[1]
                && digits[1] == digits[2]
                && digits[2] == digits[3]
                && digits[3] == digits[4]
                && digits[4] == digits[5]
                && digits[5] == digits[6]
                && digits[6] == digits[7]
                && digits[7] == digits[8]) {
            digits[8] = (digits[8] + 1) % 10;
        }
        digits[9] = cpfCheckDigit(digits, 9);
        digits[10] = cpfCheckDigit(digits, 10);
        StringBuilder cpf = new StringBuilder();
        for (int digit : digits) {
            cpf.append(digit);
        }
        return cpf.toString();
    }

    private int cpfCheckDigit(int[] digits, int length) {
        int sum = 0;
        for (int i = 0; i < length; i++) {
            sum += digits[i] * (length + 1 - i);
        }
        int mod = (sum * 10) % 11;
        return mod == 10 ? 0 : mod;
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
        assertLoginSuccessOmitsResponseUserToken(result);
        String token =
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .get("token")
                        .asText();
        assertFalse(token.isBlank());
        return token;
    }

    private void assertLoginSuccessOmitsResponseUserToken(MvcResult result) throws Exception {
        assertNull(result.getResponse().getHeader("X-User-Token"));
        String token =
                objectMapper
                        .readTree(result.getResponse().getContentAsString())
                        .path("token")
                        .asText();
        assertNull(result.getResponse().getHeader(HttpHeaders.AUTHORIZATION));
        assertFalse(token.isBlank());
    }

    private void assertLoginFailureOmitsToken(MvcResult result) throws Exception {
        assertNull(result.getResponse().getHeader("X-User-Token"));
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        assertFalse(body.has("token"));
        String authorization = result.getResponse().getHeader(HttpHeaders.AUTHORIZATION);
        assertNull(authorization);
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
