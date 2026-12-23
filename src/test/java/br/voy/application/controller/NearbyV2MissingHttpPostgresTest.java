package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.exception.DestinationMissingException;
import br.voy.domain.exception.PlaceMissingException;
import br.voy.domain.service.EntityResolutionService;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2MissingHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Autowired private EntityResolutionService entityResolutionService;
    @MockBean private DiscoverPlacesUseCase discoverPlacesUseCase;

    @Test
    @DisplayName("Missing place and destination exceptions map to 404 with i18n keys")
    void missingPlaceAndDestinationMapToNotFound() throws Exception {
        assertThrows(
                PlaceMissingException.class,
                () -> entityResolutionService.resolveStoredPair(9_999_991L, 9_999_992L));
        assertThrows(
                DestinationMissingException.class,
                () -> coverageReportService.measureAndStore("missing-destination-round16"));
        assertThrows(
                DestinationMissingException.class,
                () ->
                        openDataIngestionService.syncSource(
                                "missing-destination-round16", PlaceSource.OSM));

        doThrow(new PlaceMissingException())
                .when(discoverPlacesUseCase)
                .discover(any(), any(), any(), anyString());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Place was not found"));

        doThrow(new DestinationMissingException())
                .when(discoverPlacesUseCase)
                .discover(any(), any(), any(), anyString());
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.378")
                                .param("longitude", "-50.875"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Destination was not found"));
    }
}
