package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.entity.Place;
import br.voy.domain.usecase.DiscoverPlacesUseCase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DiscoverPlacesControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private DiscoverPlacesUseCase discoverPlacesUseCase;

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
}
