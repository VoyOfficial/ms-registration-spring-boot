package br.voy.application.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.Place;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.usecase.CuratePlaceUseCase;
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

    @Autowired MockMvc mockMvc;

    @MockBean CuratePlaceUseCase curatePlaceUseCase;

    @Test
    @DisplayName("Active curator receives 201")
    void activeCuratorReceives201() throws Exception {
        when(curatePlaceUseCase.curate("Cafe do Largo", -29.37, -50.87, null, null))
                .thenReturn(Place.builder().id(4L).name("Cafe do Largo").build());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(4))
                .andExpect(jsonPath("$.name").value("Cafe do Largo"));
    }

    @Test
    @DisplayName("Missing token returns 401")
    void missingTokenReturns401() throws Exception {
        when(curatePlaceUseCase.curate("Cafe do Largo", -29.37, -50.87, null, null))
                .thenThrow(new UnauthenticatedException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Inactive curator returns 403")
    void inactiveCuratorReturns403() throws Exception {
        when(curatePlaceUseCase.curate("Cafe do Largo", -29.37, -50.87, null, null))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isForbidden());
    }
}
