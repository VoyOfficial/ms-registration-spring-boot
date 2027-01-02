package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.usecase.GetRecommendedPlacesUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RecommendedPlacesCoordinateControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private GetRecommendedPlacesUseCase placeRecommendationUseCase;

    @Test
    @DisplayName("Should not call the use case when coordinates are out of range")
    void outOfRangeDoesNotCallUseCase() throws Exception {
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "123")
                                .param("longitude", "-50.8764"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("latitude fora do intervalo [-90, 90]"));
        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "181"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("longitude fora do intervalo [-180, 180]"));
        verify(placeRecommendationUseCase, never())
                .getRecommendedPlaces(anyDouble(), anyDouble(), any(), anyInt(), anyString());
    }
}
