package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.CuratorNotAuthorizedException;
import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.CuratorUnauthenticatedException;
import br.voy.domain.usecase.CurationUseCase;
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
class CuratorPlaceControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private CurationUseCase curationUseCase;

    @Test
    @DisplayName("A curator receives 201")
    void created() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenReturn(
                        Place.builder()
                                .id(1L)
                                .name("Cafe")
                                .latitude(-29.37)
                                .longitude(-50.87)
                                .build());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe\",\"latitude\":-29.37,\"longitude\":-50.87,\"verdict\":\"LOCAL\",\"note\":\"family\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("Missing user is 401")
    void unauthorized() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new CuratorUnauthenticatedException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe\",\"latitude\":-29.37,\"longitude\":-50.87,\"verdict\":\"LOCAL\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A user who is not a curator is 403")
    void forbidden() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new CuratorNotAuthorizedException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe\",\"latitude\":-29.37,\"longitude\":-50.87,\"verdict\":\"LOCAL\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A repeated curation is 409")
    void conflict() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new CuratorPlaceDuplicateException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe\",\"latitude\":-29.37,\"longitude\":-50.87,\"verdict\":\"LOCAL\"}"))
                .andExpect(status().isConflict());
    }
}
