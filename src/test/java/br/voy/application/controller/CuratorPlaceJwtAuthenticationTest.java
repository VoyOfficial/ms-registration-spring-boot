package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.util.Date;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class CuratorPlaceJwtAuthenticationTest {

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    private static final String PLACE_JSON =
            "{\"name\":\"Jwt Cafe\",\"latitude\":-29.34,\"longitude\":-50.83,\"verdict\":\"LOCAL\",\"note\":\"family\"}";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("A curator JWT creates the place")
    void curatorTokenIsAccepted() throws Exception {
        Long userId = insertCurator("Ana", "54000000000011", "12345678911");

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PLACE_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Jwt Cafe"))
                .andExpect(jsonPath("$.isLocal").value(true));

        mockMvc.perform(get("/v1/curators/places").header("X-User-Token", jwt(userId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Jwt Cafe"));
    }

    @Test
    @DisplayName("An authenticated user who is not a curator is forbidden")
    void authenticatedNonCuratorIsForbidden() throws Exception {
        Long userId = insertUser("Bia", "54000000000012", "12345678912");

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PLACE_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("An unknown source prefix returns 422")
    void unknownSourceIsUnprocessable() throws Exception {
        Long userId = insertCurator("Caio", "54000000000013", "12345678913");

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Jwt Cafe\",\"latitude\":-29.34,\"longitude\":-50.83,\"verdict\":\"LOCAL\",\"note\":\"family\",\"externalId\":\"NOT_A_SOURCE:1\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("A call without a user token is unauthorized")
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PLACE_JSON))
                .andExpect(status().isUnauthorized());
    }

    private Long insertCurator(String name, String phone, String cpf) {
        Long userId = insertUser(name, phone, cpf);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        return userId;
    }

    private Long insertUser(String name, String phone, String cpf) {
        Long userId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES (?, 'Silva', ?, TIMESTAMP '1990-01-01', 'MALE', 'SINGLE', 'City', 'RS', ?, 'Guide') "
                                + "RETURNING id",
                        Long.class,
                        name,
                        phone,
                        cpf);
        assertNotNull(userId);
        return userId;
    }

    private static String jwt(Long userId) throws Exception {
        SignedJWT signed =
                new SignedJWT(
                        new JWSHeader(JWSAlgorithm.HS256),
                        new JWTClaimsSet.Builder()
                                .claim("userId", userId)
                                .issuer("voy-ms-registration")
                                .audience("voy-app")
                                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                                .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                                .build());
        signed.sign(new MACSigner(HMAC_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return signed.serialize();
    }
}
