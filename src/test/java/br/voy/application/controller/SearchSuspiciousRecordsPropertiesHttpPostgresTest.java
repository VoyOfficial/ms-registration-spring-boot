package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(
        properties = {
            "voy.places.search.min-ratings-for-rank=20",
            "voy.places.search.duplicate-radius-meters=10"
        })
@AutoConfigureMockMvc
class SearchSuspiciousRecordsPropertiesHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    private static final double LATITUDE = -29.3746;
    private static final double LONGITUDE = -50.8764;

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private ObjectMapper objectMapper;

    @BeforeEach
    void cleanPlaces() {
        jdbcTemplate.execute("TRUNCATE registration.place CASCADE");
        when(googlePlacesPort.textSearch(any(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    @DisplayName("Must honor overridden min ratings and duplicate radius properties")
    void searchReadsMinRatingsAndDuplicateRadiusFromProperties() throws Exception {
        // cenary
        insertSearchPlace("gp-ten", "Ten Spot", 4.9f, 10, LATITUDE, LONGITUDE);
        insertSearchPlace("gp-twenty", "Twenty Spot", 4.0f, 20, LATITUDE + 0.01, LONGITUDE);
        insertSearchPlace("gp-a", "Same Name", 4.5f, 100, LATITUDE, LONGITUDE);
        insertSearchPlace("gp-b", "Same Name", 4.4f, 10, LATITUDE + 0.0002, LONGITUDE);

        // action
        JsonNode rated = search("spot", "Mais avaliados");
        JsonNode named = search("Same", null);

        // validation
        assertEquals(List.of("Twenty Spot", "Ten Spot"), names(rated));
        assertEquals(2, named.size());
    }

    private JsonNode search(String place, String ordination) throws Exception {
        var request =
                post("/v1/places/search")
                        .param("place", place)
                        .param("latitude", String.valueOf(LATITUDE))
                        .param("longitude", String.valueOf(LONGITUDE))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                ordination == null
                                        ? "{}"
                                        : "{\"ordination\":\"" + ordination + "\"}");
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString()).path("places");
    }

    private void insertSearchPlace(
            String googlePlaceId,
            String name,
            float rating,
            int userRatingsTotal,
            double latitude,
            double longitude) {
        jdbcTemplate.update(
                "INSERT INTO registration.place "
                        + "(name, address, city, latitude, longitude, rating, userratingstotal, google_place_id, google_types, origin, visibility, permanently_closed) "
                        + "VALUES (?, 'Rua', 'Gramado', ?, ?, ?, ?, ?, 'cafe,restaurant', 'GOOGLE', 'PUBLISHED', false)",
                name,
                latitude,
                longitude,
                rating,
                userRatingsTotal,
                googlePlaceId);
    }

    private static List<String> names(JsonNode places) {
        List<String> names = new ArrayList<>();
        places.forEach(place -> names.add(place.path("name").asText()));
        return names;
    }
}
