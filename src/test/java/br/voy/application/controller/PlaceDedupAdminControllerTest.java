package br.voy.application.controller;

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
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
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

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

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
    @DisplayName("Invalid dedup body without token returns 401")
    void invalidBodyWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A non-admin user returns 403")
    void nonAdminIsForbidden() throws Exception {
        when(placeDedupResolveUseCase.resolve(anyLong(), any()))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(
                        post("/v1/admin/places/dedup/9/resolve")
                                .header("X-User-Token", userJwt())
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
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"decision\":\"MERGE\"}"))
                .andExpect(status().isOk());
    }

    private static String userJwt() throws Exception {
        SignedJWT signed =
                new SignedJWT(
                        new JWSHeader(JWSAlgorithm.HS256),
                        new JWTClaimsSet.Builder()
                                .claim("userId", 1L)
                                .issuer("voy-ms-registration")
                                .audience("voy-app")
                                .issueTime(Date.from(Instant.now().minusSeconds(60)))
                                .expirationTime(Date.from(Instant.now().plusSeconds(3600)))
                                .build());
        signed.sign(new MACSigner(HMAC_SECRET.getBytes(StandardCharsets.UTF_8)));
        return signed.serialize();
    }
}
