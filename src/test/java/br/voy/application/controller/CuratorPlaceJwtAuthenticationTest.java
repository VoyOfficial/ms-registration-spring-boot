package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.time.Instant;
import java.util.Date;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(
        properties = {
            "spring.datasource.url=jdbc:postgresql://localhost:5432/voy_nearby_v2_it",
            "spring.datasource.username=postgres",
            "spring.datasource.password=password",
            "spring.datasource.driver-class-name=org.postgresql.Driver",
            "spring.jpa.hibernate.ddl-auto=none"
        })
@AutoConfigureMockMvc
class CuratorPlaceJwtAuthenticationTest {

    private static final String DATABASE = "voy_nearby_v2_it";

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    private static final String PLACE_JSON =
            "{\"name\":\"Jwt Cafe\",\"latitude\":-29.34,\"longitude\":-50.83,\"verdict\":\"LOCAL\",\"note\":\"family\"}";

    static {
        migrate();
    }

    @Autowired private MockMvc mockMvc;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("A curator JWT creates the place")
    void curatorTokenIsAccepted() throws Exception {
        Long userId = insertUser("Ana", "54000000000011", "12345678911");
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PLACE_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Jwt Cafe"))
                .andExpect(jsonPath("$.isLocal").value(true));
    }

    @Test
    @DisplayName("An authenticated user who is not a curator is forbidden")
    void authenticatedNonCuratorIsForbidden() throws Exception {
        Long userId = insertUser("Bia", "54000000000012", "12345678912");

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(PLACE_JSON))
                .andExpect(status().isForbidden());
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
                                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                                .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                                .build());
        signed.sign(new MACSigner(HMAC_SECRET.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        return signed.serialize();
    }

    private static void migrate() {
        try (Connection connection =
                DriverManager.getConnection(
                        "jdbc:postgresql://localhost:5432/postgres", "postgres", "password")) {
            connection.setAutoCommit(true);
            try (Statement statement = connection.createStatement()) {
                statement.execute(
                        "SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '"
                                + DATABASE
                                + "' AND pid <> pg_backend_pid()");
                statement.execute("DROP DATABASE IF EXISTS " + DATABASE);
                statement.execute("CREATE DATABASE " + DATABASE);
            }
        } catch (Exception ex) {
            throw new IllegalStateException("nearby v2 schema database", ex);
        }
        Flyway.configure()
                .dataSource("jdbc:postgresql://localhost:5432/" + DATABASE, "postgres", "password")
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }
}
