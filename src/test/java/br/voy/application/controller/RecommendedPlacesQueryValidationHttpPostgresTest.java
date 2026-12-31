package br.voy.application.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.ports.GooglePlacesPort;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import br.voy.testsupport.RecommendedPlacesTestData;
import java.sql.ResultSet;
import javax.sql.DataSource;
import org.hamcrest.Matcher;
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
    private static final String PAGE_SIZE_INVALID = "o tamanho da página deve ser no mínimo 1";
    private static final String RANGE_INVALID = "o raio de busca não pode ser negativo";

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
        assertBadRequest("pageSize", "0", equalTo(PAGE_SIZE_INVALID), true);
    }

    @Test
    @DisplayName("Don't should accept negative pageSize on recommendations")
    void pageSizeNegativeReturns400() throws Exception {
        assertBadRequest("pageSize", "-5", equalTo(PAGE_SIZE_INVALID), true);
    }

    @Test
    @DisplayName("Don't should accept negative range on recommendations")
    void negativeRangeReturns400() throws Exception {
        assertBadRequest("range", "-1", equalTo(RANGE_INVALID), true);
    }

    @Test
    @DisplayName("Must to accept omitted pageSize on recommendations")
    void omittedPageSizeStillOk() throws Exception {
        assertRecommendationsOk(recommendations());
    }

    @Test
    @DisplayName("Must to accept pageSize 1 on recommendations")
    void pageSizeOneStillOk() throws Exception {
        assertRecommendationsOk(recommendations().param("pageSize", "1"));
    }

    @Test
    @DisplayName("Must to accept omitted range on recommendations")
    void omittedRangeStillOk() throws Exception {
        assertRecommendationsOk(recommendations().param("pageSize", "5"));
    }

    @Test
    @DisplayName("Must to accept range 0 on recommendations")
    void zeroRangeStillOk() throws Exception {
        assertRecommendationsOk(recommendations().param("range", "0"));
    }

    @Test
    @DisplayName("Don't should accept pageSize above the maximum on recommendations")
    void pageSizeAboveMaxStill400() throws Exception {
        assertBadRequest("pageSize", "51", containsString("o tamanho máximo da página é"), false);
    }

    @Test
    @DisplayName("Don't should accept range above the maximum on recommendations")
    void rangeAboveMaxStill400() throws Exception {
        assertBadRequest("range", "100", containsString("raio de busca máxima é de"), false);
    }

    @Test
    @DisplayName("Must to keep Flyway 46 and Gramado seed on the migrated Postgres")
    void migratedSchemaHasFlyway46AndRecommendationSeed() throws Exception {
        try (var connection = dataSource.getConnection();
                var statement = connection.createStatement()) {
            try (ResultSet flyway =
                    statement.executeQuery(
                            "SELECT version FROM flyway_schema_history WHERE success = TRUE ORDER BY installed_rank DESC LIMIT 1")) {
                assertTrue(flyway.next());
                assertTrue(Integer.parseInt(flyway.getString("version")) >= 46);
            }
            try (ResultSet places =
                    statement.executeQuery(
                            "SELECT COUNT(*) AS total FROM registration.place WHERE status = TRUE AND end_recommendation IS NOT NULL")) {
                assertTrue(places.next());
                assertTrue(places.getInt("total") > 0);
            }
            try (ResultSet gramado =
                    statement.executeQuery(
                            "SELECT COUNT(*) AS total FROM registration.place WHERE city = 'Gramado' AND status = TRUE")) {
                assertTrue(gramado.next());
                assertTrue(gramado.getInt("total") > 0);
            }
            try (ResultSet photos =
                    statement.executeQuery(
                            "SELECT COUNT(*) AS total FROM registration.place_photos")) {
                assertTrue(photos.next());
                assertTrue(photos.getInt("total") >= 0);
            }
            try (ResultSet schema =
                    statement.executeQuery(
                            "SELECT COUNT(*) AS total FROM information_schema.tables WHERE table_schema = 'registration' AND table_name = 'place'")) {
                assertTrue(schema.next());
                assertTrue(schema.getInt("total") == 1);
            }
        }
        mockMvc.perform(recommendations().param("pageSize", "2").param("range", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray())
                .andExpect(jsonPath("$.places[0].name").isString());
    }

    @Test
    @DisplayName("Don't should accept recommendations without latitude")
    void missingLatitudeReturns400() throws Exception {
        mockMvc.perform(
                        get(RECOMMENDATIONS_PATH)
                                .param(
                                        "longitude",
                                        String.valueOf(
                                                RecommendedPlacesTestData.GRAMADO_LONGITUDE)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist());
        Mockito.verifyNoInteractions(googlePlacesPort);
    }

    @Test
    @DisplayName("Don't should accept a non numeric pageSize on recommendations")
    void nonNumericPageSizeReturns400() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist());
    }

    @Test
    @DisplayName("Don't should accept pageSize and range both invalid on recommendations")
    void pageSizeAndRangeBothInvalidReturns400() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "0").param("range", "-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(jsonPath("$.message").isString());
        Mockito.verifyNoInteractions(googlePlacesPort);
    }

    @Test
    @DisplayName("Must to accept pageSize 1 with range 10 on recommendations")
    void pageSizeOneAndRangeTenStillOk() throws Exception {
        mockMvc.perform(recommendations().param("pageSize", "1").param("range", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray())
                .andExpect(
                        jsonPath("$.places.length()")
                                .value(org.hamcrest.Matchers.lessThanOrEqualTo(1)));
    }

    private void assertBadRequest(
            String param, String value, Matcher<String> message, boolean skipGoogle)
            throws Exception {
        mockMvc.perform(recommendations().param(param, value))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.places").doesNotExist())
                .andExpect(jsonPath("$.message").value(message));
        if (skipGoogle) {
            Mockito.verifyNoInteractions(googlePlacesPort);
        }
    }

    private void assertRecommendationsOk(MockHttpServletRequestBuilder request) throws Exception {
        mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray());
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
            assertTrue(connection.getMetaData().getDatabaseProductName().contains("PostgreSQL"));
            assertTrue(connection.getCatalog().contains("voy_nearby_v2_it"));
        }
    }
}
