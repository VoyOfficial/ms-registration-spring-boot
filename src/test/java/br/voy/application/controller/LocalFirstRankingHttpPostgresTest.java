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
                "Curator Far Cafe",
                -29.388,
                -50.888,
                "CURATOR",
                true,
                false,
                null,
                "cafe",
                "cafe",
                false,
                "Gramado");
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
                "Fsq Far Cafe",
                -29.389,
                -50.889,
                "FSQ_OS",
                false,
                false,
                null,
                "cafe",
                "cafe",
                false,
                "Gramado");
        insertTyped(
                "Cadastur Far Cafe",
                -29.391,
                -50.891,
                "CADASTUR",
                false,
                false,
                null,
                "cafe",
                "cafe",
                false,
                "Gramado");
        long linkedId =
                insertTyped(
                        "Linked Far Cafe",
                        -29.387,
                        -50.887,
                        "GOOGLE",
                        false,
                        false,
                        null,
                        "cafe",
                        "cafe",
                        false,
                        "Gramado");
        jdbcTemplate.update(
                "INSERT INTO registration.place_source_link (place_id, source, external_id) VALUES (?, 'OSM', 'osm-linked-far')",
                linkedId);
        insertTyped(
                "Independent Far Cafe",
                -29.382,
                -50.879,
                "GOOGLE",
                false,
                false,
                null,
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
                "Fonte do Amor",
                -29.37805,
                -50.87505,
                "GOOGLE",
                false,
                false,
                null,
                "tourist_attraction",
                "tourist_attraction",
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
                "Sao Paulo Centro",
                -29.37835,
                -50.87535,
                "GOOGLE",
                false,
                false,
                null,
                "cafe",
                "cafe",
                false,
                "Sao Paulo Centro");
        insertTyped(
                "Untyped Row",
                -29.37836,
                -50.87536,
                "GOOGLE",
                false,
                false,
                null,
                null,
                null,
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

        assertTrue(indexOf(places, "Curator Far Cafe") < indexOf(places, "Osm Far Cafe"));
        assertTrue(indexOf(places, "Osm Far Cafe") < indexOf(places, "Independent Far Cafe"));
        assertTrue(indexOf(places, "Fsq Far Cafe") < indexOf(places, "Independent Far Cafe"));
        assertTrue(indexOf(places, "Cadastur Far Cafe") < indexOf(places, "Independent Far Cafe"));
        assertTrue(indexOf(places, "Linked Far Cafe") < indexOf(places, "Independent Far Cafe"));
        assertTrue(indexOf(places, "Independent Far Cafe") < indexOf(places, "McDonald's"));
        assertTrue(indexOf(places, "McDonald's") < indexOf(places, "Fonte do Amor"));
        assertTrue(indexOf(places, "Independent Far Cafe") < indexOf(places, "Fonte do Amor"));
        assertFalse(contains(places, "Hotel Centro"));
        assertFalse(contains(places, "Gramado"));
        assertFalse(contains(places, "Sao Paulo Centro"));
        assertFalse(contains(places, "Untyped Row"));
        assertTrue(place(places, "Curator Far Cafe").get("isLocal").asBoolean());
        assertFalse(place(places, "Osm Far Cafe").get("isLocal").asBoolean());
        assertFalse(place(places, "Fsq Far Cafe").get("isLocal").asBoolean());
        assertFalse(place(places, "Cadastur Far Cafe").get("isLocal").asBoolean());
        assertFalse(place(places, "Linked Far Cafe").get("isLocal").asBoolean());
        assertTrue(place(places, "Fonte do Amor").get("inObservation").asBoolean());
        assertEquals(
                Boolean.FALSE,
                jdbcTemplate.queryForObject(
                        "SELECT is_chain FROM registration.place WHERE name = 'McDonald''s'",
                        Boolean.class));
        assertEquals(
                "GOOGLE",
                jdbcTemplate.queryForObject(
                        "SELECT origin FROM registration.place WHERE name = 'Linked Far Cafe'",
                        String.class));
        localScoreRecomputeJob.run();
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT local_score FROM registration.place WHERE name = 'Independent Far Cafe'",
                        Double.class));
        assertEquals(
                null,
                jdbcTemplate.queryForObject(
                        "SELECT local_score FROM registration.place WHERE name = 'McDonald''s'",
                        Double.class));
    }

    @Test
    @DisplayName("An FSQ breadcrumb restaurant stays listed and ranks ahead of Google-only")
    void fsqBreadcrumbRestaurantStaysAndRanksAheadOfGoogle() throws Exception {
        insertTyped(
                "Fsq Fried Chicken",
                -29.390,
                -50.890,
                "FSQ_OS",
                false,
                false,
                null,
                "Dining and Drinking > Restaurant > Fried Chicken Joint",
                null,
                false,
                "Gramado");
        insertTyped(
                "Google Near Breadcrumb",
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

        assertTrue(contains(places, "Fsq Fried Chicken"));
        assertTrue(
                indexOf(places, "Fsq Fried Chicken") < indexOf(places, "Google Near Breadcrumb"));
        assertFalse(place(places, "Fsq Fried Chicken").get("isLocal").asBoolean());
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

    private static boolean contains(JsonNode places, String name) {
        return indexOf(places, name) != Integer.MAX_VALUE;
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
