package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.entity.DedupState;
import br.voy.domain.entity.RoleName;
import br.voy.domain.ports.CurrentUserPort;
import br.voy.domain.repository.RoleRepository;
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
    @MockBean private CurrentUserPort currentUserPort;
    @MockBean private RoleRepository roleRepository;

    @Test
    @DisplayName("Missing user token returns 401")
    void missingUserIsUnauthorized() throws Exception {
        when(currentUserPort.getCurrentUserId()).thenReturn(null);

        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A non-admin user returns 403")
    void nonAdminIsForbidden() throws Exception {
        when(currentUserPort.getCurrentUserId()).thenReturn(4L);
        when(roleRepository.hasRole(4L, RoleName.ADMIN)).thenReturn(false);

        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("An admin resolves a pending pair")
    void adminResolvesPair() throws Exception {
        when(currentUserPort.getCurrentUserId()).thenReturn(1L);
        when(roleRepository.hasRole(1L, RoleName.ADMIN)).thenReturn(true);
        when(placeDedupResolveUseCase.resolve(anyLong(), any(), anyLong()))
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
}
