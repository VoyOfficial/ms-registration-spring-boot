package br.voy.application.controller;

import static br.voy.testsupport.ValidationErrorAssertions.expectBlankDecision;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.usecase.PlaceDedupResolveUseCase;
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
class PlaceDedupAdminControllerTest {

    @Autowired private MockMvc mockMvc;

    @MockBean private PlaceDedupResolveUseCase placeDedupResolveUseCase;

    @Test
    @DisplayName("Missing user token returns 401")
    void missingUserIsUnauthorized() throws Exception {
        when(placeDedupResolveUseCase.resolve(anyLong(), any()))
                .thenThrow(new UnauthenticatedException());

        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A non-admin user returns 403")
    void nonAdminIsForbidden() throws Exception {
        when(placeDedupResolveUseCase.resolve(anyLong(), any()))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("An admin resolves a pending pair")
    void adminResolvesPair() throws Exception {
        when(placeDedupResolveUseCase.resolve(anyLong(), any()))
                .thenReturn(
                        DedupCandidate.builder()
                                .id(9L)
                                .placeAId(1L)
                                .placeBId(2L)
                                .state(DedupState.MERGED)
                                .build());

        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Blank decision returns 422")
    void blankDecisionReturns422() throws Exception {
        expectBlankDecision(
                mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")));
    }

    @Test
    @DisplayName("Blank decision on the production URI returns 422")
    void blankDecisionWithContextPathReturns422() throws Exception {
        expectBlankDecision(
                mockMvc.perform(
                        post("/api/registration/v1/admin/places/dedup/9/resolve")
                                .contextPath("/api/registration")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}")),
                "/api/registration/v1/admin/places/dedup/9/resolve");
    }

    @Test
    @DisplayName("Prefixed production URI without context path returns 404")
    void prefixedUriWithoutContextPathReturns404() throws Exception {
        mockMvc.perform(
                        post("/api/registration/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isNotFound());
    }
}
