package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.CuratorPlaceDuplicateException;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.usecase.CurationUseCase;
import br.voy.domain.usecase.ListCuratedPlacesUseCase;
import java.util.List;
import org.junit.jupiter.api.Assertions;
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

    @MockBean private ListCuratedPlacesUseCase listCuratedPlacesUseCase;

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Active curator receives 201")
    void activeCuratorReceives201() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenReturn(
                        Place.builder()
                                .id(4L)
                                .name("Cafe do Largo")
                                .latitude(-29.37)
                                .longitude(-50.87)
                                .build());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Cafe do Largo"));
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Missing token returns 401")
    void missingTokenReturns401() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new UnauthenticatedException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isUnauthorized());
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Inactive curator returns 403")
    void inactiveCuratorReturns403() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isForbidden());
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("A repeated curation is 409")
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

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("Blank curator body returns 422")
    void blankCuratorBodyReturns422() throws Exception {
        var result =
                mockMvc.perform(
                                post("/v1/curators/places")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{}"))
                        .andExpect(status().isUnprocessableEntity())
                        .andReturn();
        Assertions.assertEquals(422, result.getResponse().getStatus());
    }

    @org.junit.jupiter.api.Test
    @org.junit.jupiter.api.DisplayName("GET returns the curator's places")
    void listMine() throws Exception {
        when(listCuratedPlacesUseCase.listMine())
                .thenReturn(List.of(Place.builder().id(11L).name("Cafe").local(true).build()));

        mockMvc.perform(get("/v1/curators/places"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Cafe"))
                .andExpect(jsonPath("$[0].isLocal").value(true));
    }
}
