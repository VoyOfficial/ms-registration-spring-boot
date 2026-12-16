package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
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
    @DisplayName("Migration seeds curator users 101 through 104")
    void launchCuratorsExist() {
        Integer users =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.\"user\" WHERE id BETWEEN 101 AND 104",
                        Integer.class);
        Integer curators =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.curator "
                                + "WHERE user_id BETWEEN 101 AND 104 AND active",
                        Integer.class);
        assertEquals(4, users);
        assertEquals(4, curators);
        assertEquals(
                "Marlon",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.\"user\" WHERE id = 101", String.class));
        assertEquals(
                "Curadora 102",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.\"user\" WHERE id = 102", String.class));
        assertEquals(
                "Jonatas",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.\"user\" WHERE id = 103", String.class));
        assertEquals(
                "Lázaro",
                jdbcTemplate.queryForObject(
                        "SELECT name FROM registration.\"user\" WHERE id = 104", String.class));
    }

    @Test
    @DisplayName("JWTs for launch curators 101 and 104 can curate")
    void launchCuratorTokensAreAccepted() throws Exception {
        mockMvc.perform(
                        post("/v1/curators/places")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt(101L))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe 101\",\"latitude\":-29.35,\"longitude\":-50.84,\"verdict\":\"LOCAL\",\"note\":\"owner\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isLocal").value(true));
        mockMvc.perform(
                        post("/v1/curators/places")
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + jwt(104L))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe 104\",\"latitude\":-29.36,\"longitude\":-50.85,\"verdict\":\"LOCAL\",\"note\":\"launch\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.isLocal").value(true));
    }

    @Test
    @DisplayName("The next normal user id is above the launch curator ids")
    void nextUserIdDoesNotCollide() {
        Long id =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.\"user\" "
                                + "(name, surname, phone, date_birth, sex, marital_status, city, state, cpf, occupation) "
                                + "VALUES ('Novo', 'Usuario', '00000000000999', TIMESTAMP '1900-01-01', "
                                + "'DO_NOT_INFORM', 'SINGLE', 'Placeholder', 'NA', '00000000999', 'Nenhum') "
                                + "RETURNING id",
                        Long.class);
        assertNotNull(id);
        assertTrue(id > 104L);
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
