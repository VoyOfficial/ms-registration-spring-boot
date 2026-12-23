package br.voy.application.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2AdminHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Dedup resolve KEEP_SEPARATE and a second resolve returns 409")
    void dedupResolveHttp() throws Exception {
        Long adminId = insertAdmin();
        long a = insertPlace("Dedup A", -29.40, -50.90, false, false, null);
        long b = insertPlace("Dedup B", -29.40, -50.90, false, false, null);
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        Long candidateId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place_dedup_candidate "
                                + "(place_a_id, place_b_id, place_low_id, place_high_id, score, state) "
                                + "VALUES (?, ?, ?, ?, 0.70, 'PENDING_REVIEW') RETURNING id",
                        Long.class,
                        a,
                        b,
                        low,
                        high);
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"KEEP_SEPARATE\"}"))
                .andExpect(status().isUnauthorized());
        Long stranger = insertUser("No Admin", "54000000000993", "10987654323");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(stranger))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"KEEP_SEPARATE\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"KEEP_SEPARATE\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("CURATOR role without an active curator row is forbidden")
    void curatorRoleWithoutActiveRowIsForbidden() throws Exception {
        Long userId = insertUser("Role Only", "54000000000991", "10987654321");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"No Row Cafe\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Curator linking matches a case and accent variant of an OSM name")
    void curatorLinksAccentVariant() throws Exception {
        jdbcTemplate.update(
                "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                        + "VALUES ('Café Colonial', 'Rua', -29.379, -50.879, 'OSM', 'PUBLISHED')");
        Long userId = insertUser("Accent Curator", "54000000000990", "10987654320");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"cafe colonial\",\"latitude\":-29.379,\"longitude\":-50.879}"))
                .andExpect(status().isCreated());
        org.junit.jupiter.api.Assertions.assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE name IN ('Café Colonial', 'cafe colonial')",
                        Integer.class));
    }
}
