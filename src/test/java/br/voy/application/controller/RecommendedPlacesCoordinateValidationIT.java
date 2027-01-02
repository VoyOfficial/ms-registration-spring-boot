package br.voy.application.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.ports.TripadvisorPort;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import br.voy.testsupport.RecommendedPlacesTestData;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class RecommendedPlacesCoordinateValidationIT {

    private static final String LATITUDE_RANGE_MESSAGE = "latitude fora do intervalo [-90, 90]";
    private static final String LONGITUDE_RANGE_MESSAGE = "longitude fora do intervalo [-180, 180]";
    private static final String QA_LONGITUDE = "-50.8764";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;

    @MockBean private GooglePlacesPort googlePlacesPort;
    @MockBean private TripadvisorPort tripadvisorPort;

    @Test
    @DisplayName("Should return 400 when latitude is 123")
    void latitude123Returns400Not404() throws Exception {
        perform("123", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
    }

    @Test
    @DisplayName("Should return 400 for latitude or longitude outside the range")
    void outOfRangeLatitudeAndLongitudeReturn400() throws Exception {
        perform("-90.0001", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
        perform("90.0001", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
        perform("-29.3746", "181")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LONGITUDE_RANGE_MESSAGE));
        perform("-29.3746", "-181")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LONGITUDE_RANGE_MESSAGE));
        perform("123", "181")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
    }

    @Test
    @DisplayName("Should not reject inclusive coordinate bounds as out of range")
    void inclusiveBoundsAreNotRange400() throws Exception {
        assertNotRange400("-90", QA_LONGITUDE);
        assertNotRange400("90", QA_LONGITUDE);
        assertNotRange400("-29.3746", "-180");
        assertNotRange400("-29.3746", "180");
    }

    @Test
    @DisplayName("Should return 400 for NaN and infinities on both axes")
    void nanAndInfinityReturnRange400() throws Exception {
        perform("NaN", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
        perform("Infinity", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
        perform("-Infinity", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LATITUDE_RANGE_MESSAGE));
        perform("-29.3746", "NaN")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LONGITUDE_RANGE_MESSAGE));
        perform("-29.3746", "Infinity")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LONGITUDE_RANGE_MESSAGE));
        perform("-29.3746", "-Infinity")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(LONGITUDE_RANGE_MESSAGE));
    }

    @Test
    @DisplayName("Should keep format and missing-parameter 400 responses")
    void nonNumericAndMissingKeepCurrentStatus() throws Exception {
        perform("abc", QA_LONGITUDE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("formato errado"));
        mockMvc.perform(get("/v1/places/recommendations").param("longitude", QA_LONGITUDE))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("latitude")));
    }

    @Test
    @DisplayName("Should return 200 for Gramado and 404 for zero coordinates")
    void inRangeGramadoReturns200AndZeroZeroStays404() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param(
                                        "latitude",
                                        String.valueOf(RecommendedPlacesTestData.GRAMADO_LATITUDE))
                                .param(
                                        "longitude",
                                        String.valueOf(
                                                RecommendedPlacesTestData.GRAMADO_LONGITUDE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isNotEmpty());
        perform("0", "0")
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("não encontrado"));
    }

    private ResultActions perform(String latitude, String longitude) throws Exception {
        return mockMvc.perform(
                get("/v1/places/recommendations")
                        .param("latitude", latitude)
                        .param("longitude", longitude));
    }

    private void assertNotRange400(String latitude, String longitude) throws Exception {
        perform(latitude, longitude).andExpect(status().is(not(400)));
    }
}
