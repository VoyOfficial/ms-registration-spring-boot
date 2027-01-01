package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.application.controller.response.NearbyPlacesResponse;
import br.voy.application.controller.response.PlaceResponse;
import br.voy.domain.utils.PaginationTokenEncoder;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest(properties = {"voy.services.places.limitMaxBoundingBox=100"})
@AutoConfigureMockMvc
class RecommendedPlacesRadiusHttpPostgresTest {

    private static final String RECOMMENDATIONS = "/v1/places/recommendations";
    private static final double PORTO_ALEGRE_LATITUDE = -30.0410;
    private static final double PORTO_ALEGRE_LONGITUDE = -51.2229;
    private static final double GRAMADO_LATITUDE = -29.37855;
    private static final double GRAMADO_LONGITUDE = -50.8744;
    private static final Set<String> V21_NAMES =
            Set.of(
                    "Fonte do Amor Eterno",
                    "Portico Gramado Estilo Bavaro",
                    "Mini Mundo",
                    "Garden Park Gramado",
                    "Lago Negro",
                    "Expogramado",
                    "Belvedere Vale do Quilombo",
                    "NBA Park Gramado",
                    "Jardim do Amor",
                    "Chocolate Gramadense",
                    "Space Adventure Canela");

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;

    @Test
    @DisplayName("Must return 404 for Porto Alegre range 50 without Gramado seeds")
    void portoAlegreRange50DoesNotReturnGramadoSeeds() throws Exception {
        // cenary
        // action
        MvcResult result =
                mockMvc.perform(
                                get(RECOMMENDATIONS)
                                        .param("latitude", Double.toString(PORTO_ALEGRE_LATITUDE))
                                        .param("longitude", Double.toString(PORTO_ALEGRE_LONGITUDE))
                                        .param("range", "50"))
                        .andExpect(status().isNotFound())
                        .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

        // validation
        assertNotFoundMessage(body);
        assertNoGramadoSeeds(body);
    }

    @Test
    @DisplayName("Must return 404 for Porto Alegre default range without Gramado seeds")
    void portoAlegreDefaultRangeDoesNotReturnGramadoSeeds() throws Exception {
        // cenary
        // action
        MvcResult result =
                mockMvc.perform(
                                get(RECOMMENDATIONS)
                                        .param("latitude", Double.toString(PORTO_ALEGRE_LATITUDE))
                                        .param(
                                                "longitude",
                                                Double.toString(PORTO_ALEGRE_LONGITUDE)))
                        .andExpect(status().isNotFound())
                        .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);

        // validation
        assertNotFoundMessage(body);
        assertNoGramadoSeeds(body);
    }

    @Test
    @DisplayName("Must keep Gramado default range on local V21 sponsored places")
    void gramadoDefaultRangeStillReturnsLocalSponsoredPlaces() throws Exception {
        // cenary
        // action
        NearbyPlacesResponse response = gramadoRecommendations(null, "5", null);

        // validation
        assertNotNull(response.getPlaces());
        assertFalse(response.getPlaces().isEmpty());
        Set<String> names =
                response.getPlaces().stream()
                        .map(PlaceResponse::getName)
                        .collect(Collectors.toSet());
        assertTrue(V21_NAMES.containsAll(names));
        assertTrue(names.contains("Fonte do Amor Eterno"));
        List<PlaceResponse> places = response.getPlaces();
        if (places.size() > 1) {
            assertTrue(places.get(0).getRanking() <= places.get(1).getRanking());
        }
        assertNotNull(response.getNextTokenPage());
    }

    @Test
    @DisplayName("Must keep every Gramado range 10 distance within 10 km")
    void gramadoRange10KeepsEveryDistanceWithinTenKm() throws Exception {
        // cenary
        // action
        NearbyPlacesResponse response = gramadoRecommendations("10", "20", null);

        // validation
        assertFalse(response.getPlaces().isEmpty());
        for (PlaceResponse place : response.getPlaces()) {
            assertNotNull(place.getDistanceFromUserLocation());
            assertTrue(parseDistanceKm(place.getDistanceFromUserLocation()) <= 10.0);
        }
    }

    @Test
    @DisplayName("Must return 200 with an empty page past the last Gramado page")
    void gramadoPagePastEndReturns200Empty() throws Exception {
        // cenary
        // action
        NearbyPlacesResponse response =
                gramadoRecommendations(null, "5", PaginationTokenEncoder.encode(10_000));

        // validation
        assertNotNull(response.getPlaces());
        assertTrue(response.getPlaces().isEmpty());
    }

    @Test
    @DisplayName("Must keep the current HTTP contract for sibling recommendation bugs")
    void siblingContractsUnchangedLatitude123InvalidTokenPageSizeZeroAndNegativeRange()
            throws Exception {
        // cenary
        // action
        mockMvc.perform(
                        get(RECOMMENDATIONS)
                                .param("latitude", "123")
                                .param("longitude", Double.toString(GRAMADO_LONGITUDE)))
                .andExpect(status().isNotFound());
        NearbyPlacesResponse invalidToken = gramadoRecommendations(null, "5", "invalido");
        NearbyPlacesResponse pageSizeZero = gramadoRecommendations(null, "0", null);
        NearbyPlacesResponse negativeRange = gramadoRecommendations("-1", "5", null);

        // validation
        assertFalse(invalidToken.getPlaces().isEmpty());
        assertFalse(pageSizeZero.getPlaces().isEmpty());
        assertFalse(negativeRange.getPlaces().isEmpty());
    }

    private NearbyPlacesResponse gramadoRecommendations(
            String range, String pageSize, String nextPageToken) throws Exception {
        var request =
                get(RECOMMENDATIONS)
                        .param("latitude", Double.toString(GRAMADO_LATITUDE))
                        .param("longitude", Double.toString(GRAMADO_LONGITUDE))
                        .param("pageSize", pageSize);
        if (range != null) {
            request.param("range", range);
        }
        if (nextPageToken != null) {
            request.param("nextPageToken", nextPageToken);
        }
        MvcResult result = mockMvc.perform(request).andExpect(status().isOk()).andReturn();
        return objectMapper.readValue(
                result.getResponse().getContentAsString(StandardCharsets.UTF_8),
                NearbyPlacesResponse.class);
    }

    private void assertNotFoundMessage(String body) throws Exception {
        assertEquals("não encontrado", objectMapper.readTree(body).path("message").asText());
    }

    private static void assertNoGramadoSeeds(String body) {
        for (String name : V21_NAMES) {
            assertFalse(body.contains(name), name);
        }
    }

    private static double parseDistanceKm(String distance) {
        return Double.parseDouble(distance.replace(" km", "").trim());
    }
}
