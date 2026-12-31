package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.entity.PlaceOrigin;
import br.voy.domain.entity.PlaceVisibility;
import br.voy.domain.utils.NearbyPaginationToken;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyLocalRankingHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    private static final ObjectMapper JSON = new ObjectMapper();

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.places.v2.nearby-enabled", () -> "true");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Four comparator groups outrank distance order")
    void localGroupsOutrankDistanceOrder() throws Exception {
        insertRanked("Near Non Local", -27.101, -49.100, false, false, null, null);
        insertRanked("Far Local High", -27.130, -49.100, true, false, 0.900, null);
        insertRanked("Mid Local Low", -27.115, -49.100, true, false, 0.200, null);
        insertRanked("Observation", -27.102, -49.100, false, true, 0.990, "{\"hotspot\":0.8}");

        List<String> names = namesOf(nearby(-27.100, -49.100, "5000", null));

        assertEquals(
                List.of("Far Local High", "Mid Local Low", "Near Non Local", "Observation"), names);
        assertFalse(
                names.equals(
                        List.of(
                                "Near Non Local",
                                "Observation",
                                "Mid Local Low",
                                "Far Local High")));
    }

    @Test
    @DisplayName("Farther local with higher score outranks closer non-local")
    void fartherLocalOutranksCloserNonLocal() throws Exception {
        insertRanked("Closer Non Local", -27.201, -49.200, false, false, null, null);
        insertRanked("Farther Local", -27.230, -49.200, true, false, 0.880, null);

        List<String> names = namesOf(nearby(-27.200, -49.200, "5000", null));

        assertEquals("Farther Local", names.get(0));
        assertEquals("Closer Non Local", names.get(1));
    }

    @Test
    @DisplayName("Nearby response keeps isLocal, origin, inObservation and lastResort")
    void nearbyResponseKeepsLocalAndOrigin() throws Exception {
        insertRanked("Local Origin Place", -27.301, -49.300, true, false, 0.700, null);
        insertRanked(
                "Observation Place", -27.302, -49.300, false, true, 0.100, "{\"hotspot\":0.4}");

        JsonNode places = placesOf(nearby(-27.300, -49.300, "5000", null));
        JsonNode local = places.get(0);
        JsonNode observation = places.get(1);

        assertEquals("Local Origin Place", local.path("name").asText());
        assertTrue(local.path("isLocal").asBoolean());
        assertEquals("OSM", local.path("origin").asText());
        assertFalse(local.path("inObservation").asBoolean());
        assertFalse(local.path("lastResort").asBoolean());
        assertEquals("Observation Place", observation.path("name").asText());
        assertTrue(observation.path("inObservation").asBoolean());
        assertFalse(observation.path("lastResort").asBoolean());
    }

    @Test
    @DisplayName("Second page continues local order that differs from distance order")
    void secondPageContinuesLocalOrder() throws Exception {
        List<String> localOrder = new ArrayList<>();
        List<String> distanceOrder = new ArrayList<>();
        for (int i = 0; i < 21; i++) {
            String name = "Rank Page " + i;
            boolean local = i % 2 == 0;
            Double score = local ? 0.90 - (i * 0.01) : null;
            insertRanked(name, -27.400 - (i * 0.0003), -49.400, local, false, score, null);
            distanceOrder.add(name);
        }
        for (int i = 0; i < 21; i += 2) {
            localOrder.add("Rank Page " + i);
        }
        for (int i = 1; i < 21; i += 2) {
            localOrder.add("Rank Page " + i);
        }
        assertFalse(localOrder.equals(distanceOrder));

        JsonNode first = JSON.readTree(nearby(-27.400, -49.400, "5000", null));
        List<String> firstNames = namesOf(first);
        assertEquals(20, firstNames.size());
        String token = first.path("nextPageToken").asText();
        JsonNode second = JSON.readTree(nearby(-27.400, -49.400, "5000", token));
        List<String> secondNames = namesOf(second);

        List<String> combined = new ArrayList<>(firstNames);
        combined.addAll(secondNames);
        assertEquals(localOrder, combined);
        Set<Long> ids = new HashSet<>();
        for (JsonNode place : first.path("places")) {
            assertTrue(ids.add(place.path("id").asLong()));
        }
        for (JsonNode place : second.path("places")) {
            assertTrue(ids.add(place.path("id").asLong()));
        }
        assertEquals(21, ids.size());
    }

    @Test
    @DisplayName("VERSION 2 token is 400 when ranking is on")
    void oldDistanceTokenIs400WhenRankingOn() throws Exception {
        insertRanked("Token Place", -27.501, -49.500, true, false, 0.5, null);
        String token =
                NearbyPaginationToken.encode(
                        new NearbyPaginationToken.State(
                                NearbyPaginationToken.bindingOf(-27.500, -49.500, 5000, ""),
                                1L,
                                new NearbyPaginationToken.Cursor(100L, 1L, null),
                                List.of(),
                                null,
                                true,
                                System.currentTimeMillis() + 60_000L),
                        false);

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-27.500")
                                .param("longitude", "-49.500")
                                .param("radius", "5000")
                                .param("nextPageToken", token))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "The pagination token is invalid or expired. Start again without nextPageToken."));
    }

    @Test
    @DisplayName("Invalid token stays 400, default radius stays 5 km, first page has 20 items")
    void invalidTokenStays400AndFiveKmDefaultHolds() throws Exception {
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-27.600")
                                .param("longitude", "-49.600")
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "The pagination token is invalid or expired. Start again without nextPageToken."));

        insertRanked("Inside Five Km Rank", -27.6404, -49.600, true, false, 0.9, null);
        insertRanked("Outside Five Km Rank", -27.6540, -49.600, true, false, 0.8, null);
        String body = nearby(-27.600, -49.600, null, null);
        assertTrue(body.contains("Inside Five Km Rank"));
        assertFalse(body.contains("Outside Five Km Rank"));

        for (int i = 0; i < 21; i++) {
            insertRanked(
                    "Full Page " + i, -27.700 - (i * 0.0002), -49.700, false, false, null, null);
        }
        JsonNode first = JSON.readTree(nearby(-27.700, -49.700, "5000", null));
        assertEquals(20, first.path("places").size());
        assertFalse(first.path("nextPageToken").asText().isBlank());
    }

    @Test
    @DisplayName("Empty nearby stays 200 with places empty")
    void emptyNearbyIs200WithEmptyPlaces() throws Exception {
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-26.100")
                                .param("longitude", "-48.100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray())
                .andExpect(jsonPath("$.places").isEmpty());
    }

    @Test
    @DisplayName("Google fill is reordered by local relevance and closed hits stay out")
    void googleFillIsReorderedByLocalRelevance() throws Exception {
        insertRanked("Db Seed", -27.801, -49.800, false, false, null, null);
        Place closer =
                Place.builder()
                        .name("Google Closer Non Local")
                        .googlePlaceId("ChIJ-rank-closer")
                        .latitude(-27.8015)
                        .longitude(-49.800)
                        .origin(PlaceOrigin.GOOGLE)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place fartherLocal =
                Place.builder()
                        .name("Google Far Local")
                        .googlePlaceId("ChIJ-rank-local")
                        .latitude(-27.820)
                        .longitude(-49.800)
                        .origin(PlaceOrigin.GOOGLE)
                        .local(true)
                        .localScore(new BigDecimal("0.950"))
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        Place closed =
                Place.builder()
                        .name("Google Closed Hit")
                        .googlePlaceId("ChIJ-rank-closed")
                        .latitude(-27.802)
                        .longitude(-49.800)
                        .origin(PlaceOrigin.GOOGLE)
                        .permanentlyClosed(true)
                        .visibility(PlaceVisibility.PUBLISHED)
                        .build();
        NearbyPlaces googlePage = new NearbyPlaces(List.of(closer, fartherLocal, closed), null);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(googlePage);

        List<String> names = namesOf(nearby(-27.800, -49.800, "5000", null));

        assertTrue(names.contains("Google Far Local"));
        assertTrue(names.contains("Google Closer Non Local"));
        assertFalse(names.contains("Google Closed Hit"));
        assertTrue(names.indexOf("Google Far Local") < names.indexOf("Google Closer Non Local"));
    }

    private long insertRanked(
            String name,
            double lat,
            double lon,
            boolean local,
            boolean observation,
            Double score,
            String signals) {
        long id = insertPlace(name, lat, lon, local, observation, score);
        if (signals != null) {
            jdbcTemplate.update(
                    "UPDATE registration.place SET local_score_signals = ?::jsonb WHERE id = ?",
                    signals,
                    id);
        }
        return id;
    }

    private String nearby(double lat, double lon, String radius, String token) throws Exception {
        var request =
                get("/v1/places")
                        .param("latitude", Double.toString(lat))
                        .param("longitude", Double.toString(lon));
        if (radius != null) {
            request = request.param("radius", radius);
        }
        if (token != null) {
            request = request.param("nextPageToken", token);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return result.getResponse().getContentAsString();
    }

    private static JsonNode placesOf(String body) throws Exception {
        return JSON.readTree(body).path("places");
    }

    private static List<String> namesOf(String body) throws Exception {
        return namesOf(JSON.readTree(body));
    }

    private static List<String> namesOf(JsonNode root) {
        List<String> names = new ArrayList<>();
        for (JsonNode place : root.path("places")) {
            names.add(place.path("name").asText());
        }
        return names;
    }
}
