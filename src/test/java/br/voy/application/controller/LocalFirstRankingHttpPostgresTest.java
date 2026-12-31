package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class LocalFirstRankingHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    private final ObjectMapper mapper = new ObjectMapper();

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Discover ranks own-base ahead of closer Google and drops non-visit rows")
    void discoverRanksOwnBaseAndFiltersVisitTypes() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.tourist_hotspot");
        insertTyped(
                "Osm Far Cafe",
                -29.390,
                -50.890,
                "OSM",
                false,
                false,
                null,
                "cafe",
                "cafe",
                false,
                "Gramado");
        insertTyped(
                "Google Near Cafe",
                -29.3781,
                -50.8751,
                "GOOGLE",
                false,
                false,
                0.8,
                "cafe",
                "cafe",
                false,
                "Gramado");
        insertTyped(
                "McDonald's",
                -29.3782,
                -50.8752,
                "GOOGLE",
                false,
                false,
                null,
                "restaurant",
                "restaurant",
                false,
                "Gramado");
        insertTyped(
                "Hotel Centro",
                -29.3783,
                -50.8753,
                "GOOGLE",
                false,
                false,
                null,
                "lodging",
                "lodging",
                false,
                "Gramado");
        insertTyped(
                "Gramado",
                -29.3784,
                -50.8754,
                "GOOGLE",
                false,
                false,
                null,
                "locality",
                "locality,political",
                false,
                "Gramado");
        insertTyped(
                "Fonte do Amor",
                -29.3785,
                -50.8755,
                "GOOGLE",
                false,
                false,
                null,
                "tourist_attraction",
                "tourist_attraction",
                false,
                "Gramado");

        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875")
                                        .param("radius", "5000"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode places = mapper.readTree(result.getResponse().getContentAsString()).get("places");
        String body = result.getResponse().getContentAsString();

        assertTrue(indexOf(places, "Osm Far Cafe") < indexOf(places, "Google Near Cafe"));
        assertTrue(indexOf(places, "Google Near Cafe") < indexOf(places, "McDonald's"));
        assertTrue(indexOf(places, "McDonald's") < indexOf(places, "Fonte do Amor"));
        assertFalse(body.contains("Hotel Centro"));
        assertFalse(body.contains("\"name\":\"Gramado\""));
        assertFalse(place(places, "Osm Far Cafe").get("isLocal").asBoolean());
        assertTrue(place(places, "Fonte do Amor").get("inObservation").asBoolean());
        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT is_chain FROM registration.place WHERE name = 'McDonald''s'",
                        Boolean.class));
        assertEquals(
                "GOOGLE",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE name = 'Google Near Cafe'",
                        String.class));
        localScoreRecomputeJob.run();
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT local_score FROM registration.place WHERE name = 'Google Near Cafe'",
                        Double.class));
    }

    @Test
    @DisplayName("A Google row linked to OSM ranks ahead of a closer Google-only row")
    void linkedGoogleRowRanksAsOwnBase() throws Exception {
        long linkedId =
                insertTyped(
                        "Linked Far Cafe",
                        -29.390,
                        -50.890,
                        "GOOGLE",
                        false,
                        false,
                        null,
                        "cafe",
                        "cafe",
                        false,
                        "Gramado");
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id, linked_at) "
                        + "VALUES (?, 'OSM', 'node/linked-far', NOW())",
                linkedId);
        insertTyped(
                "Closer Google Cafe",
                -29.3781,
                -50.8751,
                "GOOGLE",
                false,
                false,
                null,
                "cafe",
                "cafe",
                false,
                "Gramado");

        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.378")
                                        .param("longitude", "-50.875")
                                        .param("radius", "5000"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode places = mapper.readTree(result.getResponse().getContentAsString()).get("places");

        assertEquals(
                "GOOGLE",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE id = ?",
                        String.class,
                        linkedId));
        assertTrue(indexOf(places, "Linked Far Cafe") < indexOf(places, "Closer Google Cafe"));
        assertFalse(place(places, "Linked Far Cafe").get("isLocal").asBoolean());
    }

    private long insertTyped(
            String name,
            double lat,
            double lon,
            String origin,
            boolean local,
            boolean observation,
            Double score,
            String category,
            String types,
            boolean chain,
            String city) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, origin, is_local, em_observacao, visibility, local_score, category, google_types, is_chain, destination_id) "
                        + "VALUES (?, 'Rua', ?, ?, ?, ?, ?, ?, 'PUBLISHED', ?, ?, ?, ?, "
                        + "(SELECT id FROM registration.destination WHERE slug = 'gramado-canela')) RETURNING id",
                Long.class,
                name,
                city,
                lat,
                lon,
                origin,
                local,
                observation,
                score,
                category,
                types,
                chain);
    }

    private static int indexOf(JsonNode places, String name) {
        for (int index = 0; index < places.size(); index++) {
            if (name.equals(places.get(index).get("name").asText())) {
                return index;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static JsonNode place(JsonNode places, String name) {
        for (JsonNode node : places) {
            if (name.equals(node.get("name").asText())) {
                return node;
            }
        }
        throw new AssertionError(name);
    }
}
