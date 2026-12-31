package br.voy.application.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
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
    @DisplayName("Blank dedup decision returns 422")
    void dedupResolveBlankDecisionReturns422() throws Exception {
        Long adminId = insertAdminUser("Admin Blank", "54000000000801", "10987654301");
        Long candidateId = insertPendingDedupCandidate("Blank A", "Blank B");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Validation"))
                .andExpect(jsonPath("$.message").value("Validation Error"))
                .andExpect(jsonPath("$.errors.decision").value("must not be blank"));
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Validation"))
                .andExpect(jsonPath("$.message").value("Validation Error"))
                .andExpect(jsonPath("$.errors.decision").value("must not be blank"));
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\" \"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Validation"))
                .andExpect(jsonPath("$.message").value("Validation Error"))
                .andExpect(jsonPath("$.errors.decision").value("must not be blank"));
    }

    @Test
    @DisplayName("Issue reproduction without user token returns 422")
    void dedupResolveIssueReproductionReturns422() throws Exception {
        mockMvc.perform(
                        post("/api/registration/v1/admin/places/dedup/999999999/resolve")
                                .contextPath("/api/registration")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.error").value("Validation"))
                .andExpect(jsonPath("$.message").value("Validation Error"))
                .andExpect(jsonPath("$.errors.decision").value("must not be blank"))
                .andExpect(
                        jsonPath("$.path")
                                .value(
                                        "/api/registration/v1/admin/places/dedup/999999999/resolve"));
    }

    @Test
    @DisplayName("Unknown dedup decision returns 422")
    void dedupResolveUnknownDecisionReturns422() throws Exception {
        Long adminId = insertAdminUser("Admin Unknown", "54000000000802", "10987654302");
        Long candidateId = insertPendingDedupCandidate("Unknown A", "Unknown B");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/" + candidateId + "/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"NOPE\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.message")
                                .value("Dedup decision must be MERGE or KEEP_SEPARATE"));
    }

    @Test
    @DisplayName("Unknown dedup candidate returns 404")
    void dedupResolveUnknownCandidateReturns404() throws Exception {
        Long adminId = insertAdminUser("Admin Missing", "54000000000803", "10987654303");
        mockMvc.perform(
                        post("/v1/admin/places/dedup/999999999/resolve")
                                .header("X-User-Token", jwt(adminId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Dedup candidate was not found"));
    }

    private Long insertAdminUser(String name, String phone, String cpf) {
        Long userId = insertUser(name, phone, cpf);
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'ADMIN'",
                userId);
        return userId;
    }

    private Long insertPendingDedupCandidate(String leftName, String rightName) {
        long a = insertPlace(leftName, -29.40, -50.90, false, false, null);
        long b = insertPlace(rightName, -29.40, -50.90, false, false, null);
        long low = Math.min(a, b);
        long high = Math.max(a, b);
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place_dedup_candidate "
                        + "(place_a_id, place_b_id, place_low_id, place_high_id, score, state) "
                        + "VALUES (?, ?, ?, ?, 0.70, 'PENDING_REVIEW') RETURNING id",
                Long.class,
                a,
                b,
                low,
                high);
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

    @Test
    @DisplayName("Curator source link without a published survivor returns 409")
    void curatorSourceLinkWithoutPublishedSurvivorConflicts() throws Exception {
        Long hiddenSurvivor =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility) "
                                + "VALUES ('Hidden Link Survivor', 'Rua', -29.381, -50.881, 'OSM', 'PENDING_REVIEW') RETURNING id",
                        Long.class);
        Long absorbed =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place (name, address, latitude, longitude, origin, visibility, merged_into_id) "
                                + "VALUES ('Absorbed Link Holder', 'Rua', -29.381, -50.881, 'OSM', 'PUBLISHED', ?) RETURNING id",
                        Long.class,
                        hiddenSurvivor);
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) "
                        + "VALUES (?, 'OSM', 'node/round15-conflict', CURRENT_TIMESTAMP)",
                absorbed);
        Long userId = insertUser("Conflict Curator", "54000000000989", "10987654319");
        jdbcTemplate.update(
                "INSERT INTO registration.user_role (user_id, role_id) "
                        + "SELECT ?, id FROM registration.role WHERE name = 'CURATOR'",
                userId);
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
        int before =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class);

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", jwt(userId))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Hidden Link Survivor\",\"latitude\":-29.381,\"longitude\":-50.881,\"externalId\":\"OSM:node/round15-conflict\"}"))
                .andExpect(status().isConflict())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "This place cannot be saved because its published survivor is unavailable"));

        org.junit.jupiter.api.Assertions.assertEquals(
                before,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place", Integer.class));
        org.junit.jupiter.api.Assertions.assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT is_local FROM registration.place WHERE id = ?",
                        Boolean.class,
                        hiddenSurvivor));
    }

    @Test
    @DisplayName("Curator scoring uses only hotspots of the place destination")
    void curatorScoreUsesDestinationHotspots() throws Exception {
        Long otherDestination =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.destination (slug, name, centroid_latitude, centroid_longitude, polygon_geojson, buffer_km, default_radius_km) "
                                + "VALUES ('other-dest', 'Other', -10.0, -40.0, '{\"type\":\"Polygon\",\"coordinates\":[[[-40.1,-10.1],[-39.9,-10.1],[-39.9,-9.9],[-40.1,-9.9],[-40.1,-10.1]]]}', 3, 10) RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.tourist_hotspot (destination_id, name, latitude, longitude, radius_meters, weight) "
                        + "VALUES (?, 'Foreign Hotspot', -29.372, -50.872, 5000, 1)",
                otherDestination);
        Long userId = insertUser("Hotspot Curator", "54000000000988", "10987654318");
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
                                        "{\"name\":\"Hotspot Scope Cafe\",\"latitude\":-29.372,\"longitude\":-50.872}"))
                .andExpect(status().isCreated());
        org.junit.jupiter.api.Assertions.assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT em_observacao FROM registration.place WHERE name = 'Hotspot Scope Cafe'",
                        Boolean.class));
    }
}
