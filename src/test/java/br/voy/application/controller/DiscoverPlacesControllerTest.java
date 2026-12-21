package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.exception.DiscoverSnapshotUnavailableException;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import br.voy.domain.usecase.GetNearbyPlacesUseCase;
import br.voy.domain.usecase.GetPlaceDetailsUseCase;
import br.voy.domain.usecase.GetRecommendedPlacesUseCase;
import br.voy.domain.usecase.PlaceRegistryUseCase;
import br.voy.domain.usecase.SearchPlacesUseCase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import slice.DiscoverPlacesWebSlice;

@WebMvcTest(controllers = PlaceController.class)
@ContextConfiguration(classes = DiscoverPlacesWebSlice.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class DiscoverPlacesControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private DiscoverPlacesUseCase discoverPlacesUseCase;
    @MockBean private GetNearbyPlacesUseCase getNearbyPlacesUseCase;
    @MockBean private GetPlaceDetailsUseCase getPlaceDetailsUseCase;
    @MockBean private PlaceRegistryUseCase placeRegistryUseCase;
    @MockBean private GetRecommendedPlacesUseCase getRecommendedPlacesUseCase;
    @MockBean private SearchPlacesUseCase searchPlacesUseCase;

    @Test
    @DisplayName("Discover returns 200 with the local page")
    void discoverReturnsOk() throws Exception {
        when(discoverPlacesUseCase.discover(any(), any(), any(), anyString()))
                .thenReturn(
                        new NearbyPlaces(
                                List.of(
                                        Place.builder()
                                                .id(1L)
                                                .name("Cafe")
                                                .latitude(-29.37)
                                                .longitude(-50.87)
                                                .build()),
                                null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.37")
                                .param("longitude", "-50.87"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places[0].name").value("Cafe"));
    }

    @Test
    @DisplayName("Discover returns 204 when the first page is empty")
    void discoverReturnsNoContent() throws Exception {
        when(discoverPlacesUseCase.discover(any(), any(), any(), anyString()))
                .thenReturn(new NearbyPlaces(List.of(), null));

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.37")
                                .param("longitude", "-50.87"))
                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("Discover returns 400 when latitude is missing")
    void discoverRequiresCoordinates() throws Exception {
        mockMvc.perform(get("/v1/places/discover").param("longitude", "-50.87"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Discover returns 503 when the snapshot store cannot keep a next page")
    void discoverSnapshotUnavailable() throws Exception {
        when(discoverPlacesUseCase.discover(any(), any(), any(), anyString()))
                .thenThrow(new DiscoverSnapshotUnavailableException());

        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.37")
                                .param("longitude", "-50.87"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Discover pagination is temporarily unavailable because the snapshot store is full. Retry shortly."));
    }
}
