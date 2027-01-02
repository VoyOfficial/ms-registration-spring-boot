package br.voy.application.advice;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.exception.InvalidPaginationTokenException;
import br.voy.domain.service.GetNearbyPlacesService;
import br.voy.domain.service.GetRecommendedPlacesService;
import br.voy.domain.service.SearchPlacesService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class InvalidPaginationTokenAdviceTest {

    private static final String INVALID_TOKEN_MESSAGE =
            "The pagination token is invalid or expired. Start again without nextPageToken.";

    @Autowired private MockMvc mockMvc;

    @MockBean private GetNearbyPlacesService getNearbyPlacesService;

    @MockBean private GetRecommendedPlacesService getRecommendedPlacesService;

    @MockBean private SearchPlacesService searchPlacesService;

    @Test
    @DisplayName("Should return 400 when the nearby pagination token is invalid")
    void shouldReturn400WhenNearbyPaginationTokenIsInvalid() throws Exception {
        doThrow(new InvalidPaginationTokenException("malformed"))
                .when(getNearbyPlacesService)
                .getNearbyPlaces(any(), any(), any(), any());

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.366054")
                                .param("longitude", "-50.877113")
                                .param("radius", "5000")
                                .param("placeType", "shopping_mall")
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
    }

    @Test
    @DisplayName("Should return 400 when a nearby token is reused after only the radius changes")
    void shouldReturn400WhenNearbyTokenIsReusedAfterOnlyTheRadiusChanges() throws Exception {
        doThrow(new InvalidPaginationTokenException("search changed"))
                .when(getNearbyPlacesService)
                .getNearbyPlaces(any(), eq(8000), eq("shopping_mall"), eq("page-1-token"));

        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-29.366054")
                                .param("longitude", "-50.877113")
                                .param("radius", "8000")
                                .param("placeType", "shopping_mall")
                                .param("nextPageToken", "page-1-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
    }

    @Test
    @DisplayName("Should return 400 when the recommendations pagination token is invalid")
    void shouldReturn400WhenRecommendationsPaginationTokenIsInvalid() throws Exception {
        doThrow(new InvalidPaginationTokenException("malformed"))
                .when(getRecommendedPlacesService)
                .getRecommendedPlaces(any(), any(), any(), any(), any());

        mockMvc.perform(
                        get("/v1/places/recommendations")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("nextPageToken", "invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
    }

    @Test
    @DisplayName("Should return 400 when the search pagination token is invalid")
    void shouldReturn400WhenSearchPaginationTokenIsInvalid() throws Exception {
        doThrow(new InvalidPaginationTokenException("malformed"))
                .when(searchPlacesService)
                .searchPlaces(any(), any(), any(), any(), any());

        mockMvc.perform(
                        post("/v1/places/search")
                                .contentType(MediaType.APPLICATION_JSON)
                                .param("place", "restaurante")
                                .param("latitude", "-29.3746")
                                .param("longitude", "-50.8764")
                                .param("nextPageToken", "invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
    }
}
