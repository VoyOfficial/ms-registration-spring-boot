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
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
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

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    @Autowired private MockMvc mockMvc;

    @MockBean private CurationUseCase curationUseCase;

    @MockBean private ListCuratedPlacesUseCase listCuratedPlacesUseCase;

    @Test
    @DisplayName("Active curator receives 201")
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
                                .header("X-User-Token", userJwt())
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
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new UnauthenticatedException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Invalid curator body without token returns 401")
    void invalidBodyWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                        post("/v1/curators/places")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Inactive curator returns 403")
    void inactiveCuratorReturns403() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe do Largo\",\"latitude\":-29.37,\"longitude\":-50.87}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("A repeated curation is 409")
    void conflict() throws Exception {
        when(curationUseCase.curate(any(), any(), any(), any()))
                .thenThrow(new CuratorPlaceDuplicateException());

        mockMvc.perform(
                        post("/v1/curators/places")
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Cafe\",\"latitude\":-29.37,\"longitude\":-50.87,\"verdict\":\"LOCAL\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("GET returns the curator's places")
    void listMine() throws Exception {
        when(listCuratedPlacesUseCase.listMine())
                .thenReturn(List.of(Place.builder().id(11L).name("Cafe").local(true).build()));

        mockMvc.perform(get("/v1/curators/places").header("X-User-Token", userJwt()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Cafe"))
                .andExpect(jsonPath("$[0].isLocal").value(true));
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
