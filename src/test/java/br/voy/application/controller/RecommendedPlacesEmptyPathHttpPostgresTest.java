package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class RecommendedPlacesEmptyPathHttpPostgresTest {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("Sao Paulo without active sponsors returns 404 nao encontrado")
    void saoPauloWithoutSponsorsReturns404() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("não encontrado"));
    }

    @Test
    @DisplayName("Gramado seed still returns 200 sorted by ranking then distance")
    void gramadoSeedStillReturns200SortedByRankingThenDistance() throws Exception {
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764")
                                        .param("pageSize", "20"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places").isArray())
                        .andReturn();
        JsonNode places =
                objectMapper.readTree(result.getResponse().getContentAsString()).path("places");
        assertTrue(places.size() > 0);
        List<Integer> rankings = new ArrayList<>();
        List<Double> distances = new ArrayList<>();
        for (JsonNode place : places) {
            JsonNode rankingNode = place.path("ranking");
            rankings.add(
                    rankingNode.isMissingNode() || rankingNode.isNull()
                            ? null
                            : rankingNode.asInt());
            String distance = place.path("distanceFromUserLocation").asText("");
            distances.add(
                    distance.isBlank() ? 0d : Double.parseDouble(distance.replace(" km", "")));
        }
        for (int i = 1; i < rankings.size(); i++) {
            Integer previous = rankings.get(i - 1);
            Integer current = rankings.get(i);
            if (previous == null && current == null) {
                assertTrue(distances.get(i - 1) <= distances.get(i));
            } else if (previous == null) {
                assertTrue(current == null);
            } else if (current == null) {
                assertTrue(previous != null);
            } else {
                assertTrue(previous <= current);
                if (previous.equals(current)) {
                    assertTrue(distances.get(i - 1) <= distances.get(i));
                }
            }
        }
    }

    @Test
    @DisplayName("Organic Sao Paulo places with photos stay out when seed is disabled")
    void organicSaoPauloPlacesStayOutWhenSeedDisabled() throws Exception {
        // cenary
        insertOrganicSaoPauloPlaces(50);
        Long windowlessId =
                jdbcTemplate.queryForObject(
                        "INSERT INTO registration.place "
                                + "(name, address, city, state, latitude, longitude, status, origin, visibility, google_place_id) "
                                + "VALUES ('SP Windowless', 'Rua', 'Sao Paulo', 'SP', -23.5614, -46.6559, TRUE, 'GOOGLE', 'PUBLISHED', 'ChIJSpWindowless90') "
                                + "RETURNING id",
                        Long.class);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) "
                        + "VALUES (?, 'windowless-photo-90', decode('YWJj', 'base64'), 10, 10)",
                windowlessId);

        // action
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("não encontrado"));

        // validation
        Integer organic =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE google_place_id LIKE 'ChIJSpOrganic90%'",
                        Integer.class);
        assertEquals(50, organic);
        Integer windowless =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE id = ? AND status = TRUE AND end_recommendation IS NULL",
                        Integer.class,
                        windowlessId);
        assertEquals(1, windowless);
    }

    @Test
    @DisplayName("Gramado page still hydrates the principal photo")
    void gramadoPageStillHydratesPrincipalPhoto() throws Exception {
        Long placeId =
                jdbcTemplate.queryForObject(
                        "SELECT id FROM registration.place WHERE google_place_id = 'ChIJsdUuyRc1GZURg7Hy1kfaAeU'",
                        Long.class);
        jdbcTemplate.update("DELETE FROM registration.place_photos WHERE place_id = ?", placeId);
        jdbcTemplate.update(
                "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) "
                        + "VALUES (?, 'rec-photo-90', decode('YWJj', 'base64'), 10, 10)",
                placeId);
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/recommendations")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764")
                                        .param("pageSize", "20"))
                        .andExpect(status().isOk())
                        .andReturn();
        JsonNode places =
                objectMapper.readTree(result.getResponse().getContentAsString()).path("places");
        boolean found = false;
        for (JsonNode place : places) {
            if (place.path("id").asLong() == placeId) {
                assertFalse(place.path("photo").asText("").isBlank());
                found = true;
            }
        }
        assertTrue(found);
    }

    private void insertOrganicSaoPauloPlaces(int count) {
        for (int i = 0; i < count; i++) {
            double lat = -23.5614 + ((i % 10) - 5) * 0.01;
            double lon = -46.6559 + ((i / 10) - 2) * 0.01;
            Long id =
                    jdbcTemplate.queryForObject(
                            "INSERT INTO registration.place "
                                    + "(name, address, city, state, latitude, longitude, status, origin, visibility, google_place_id) "
                                    + "VALUES (?, ?, 'Sao Paulo', 'SP', ?, ?, FALSE, 'GOOGLE', 'PUBLISHED', ?) RETURNING id",
                            Long.class,
                            "SP Organic " + i,
                            "Rua Teste " + i,
                            lat,
                            lon,
                            "ChIJSpOrganic90" + i);
            jdbcTemplate.update(
                    "INSERT INTO registration.place_photos (place_id, photo_reference, image_base64, height, width) "
                            + "VALUES (?, ?, decode('YWJj', 'base64'), 10, 10)",
                    id,
                    "org-photo-" + i);
        }
    }
}
