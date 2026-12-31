package br.voy.application.controller;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.ports.GooglePlacesPort;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import br.voy.testsupport.RecommendedPlacesTestData;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@Tag("postgres")
@SpringBootTest
@AutoConfigureMockMvc
class RecommendedPlacesQueryValidationHttpPostgresTest {

    private static final String RECOMMENDATIONS_PATH = "/v1/places/recommendations";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private MockMvc mockMvc;

    @Autowired private DataSource dataSource;

    @MockBean private GooglePlacesPort googlePlacesPort;

    @BeforeEach
    void requirePostgres() throws Exception {
        assertPostgresDatasource();
    }

    @Test
    @DisplayName("Don't should accept pageSize 0 on recommendations")
    void pageSizeZeroReturns400() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(jsonPath("$.message").value("o tamanho da página deve ser no mínimo 1"));
        Mockito.verifyNoInteractions(googlePlacesPort);
    }

    @Test
    @DisplayName("Don't should accept negative pageSize on recommendations")
    void pageSizeNegativeReturns400() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "-5"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(jsonPath("$.message").value("o tamanho da página deve ser no mínimo 1"));
        Mockito.verifyNoInteractions(googlePlacesPort);
    }

    @Test
    @DisplayName("Don't should accept negative range on recommendations")
    void negativeRangeReturns400() throws Exception {
        mockMvc.perform(recommendations().param("range", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(jsonPath("$.message").value("o raio de busca não pode ser negativo"));
        Mockito.verifyNoInteractions(googlePlacesPort);
    }

    @Test
    @DisplayName("Must to accept omitted pageSize on recommendations")
    void omittedPageSizeStillOk() throws Exception {
        mockMvc.perform(recommendations())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray());
    }

    @Test
    @DisplayName("Must to accept pageSize 1 on recommendations")
    void pageSizeOneStillOk() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray());
    }

    @Test
    @DisplayName("Must to accept omitted range on recommendations")
    void omittedRangeStillOk() throws Exception {
        mockMvc.perform(recommendations())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray());
    }

    @Test
    @DisplayName("Must to accept range 0 on recommendations")
    void zeroRangeStillOk() throws Exception {
        mockMvc.perform(recommendations().param("range", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray());
    }

    @Test
    @DisplayName("Don't should accept pageSize above the maximum on recommendations")
    void pageSizeAboveMaxStill400() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "51"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(
                        jsonPath("$.message")
                                .value(containsString("o tamanho máximo da página é")));
    }

    @Test
    @DisplayName("Don't should accept range above the maximum on recommendations")
    void rangeAboveMaxStill400() throws Exception {
        mockMvc.perform(recommendations().param("range", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(
                        jsonPath("$.message").value(containsString("raio de busca máxima é de")));
    }

    private MockHttpServletRequestBuilder recommendations() {
        return get(RECOMMENDATIONS_PATH)
                .param("latitude", String.valueOf(RecommendedPlacesTestData.GRAMADO_LATITUDE))
                .param("longitude", String.valueOf(RecommendedPlacesTestData.GRAMADO_LONGITUDE));
    }

    private void assertPostgresDatasource() throws Exception {
        try (var connection = dataSource.getConnection()) {
            var url = connection.getMetaData().getURL();
            assertTrue(url.contains("postgresql"), url);
            assertTrue(url.contains("voy_nearby_v2_it"), url);
        }
    }
}
