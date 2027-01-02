package br.voy.application.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.exception.ForbiddenException;
import br.voy.domain.exception.UnauthenticatedException;
import br.voy.domain.usecase.CreateCuratorUseCase;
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
class AdminCuratorControllerTest {

    private static final String HMAC_SECRET = "voy-jwt-hmac-secret-test-32bytes";

    @Autowired MockMvc mockMvc;

    @MockBean CreateCuratorUseCase createCuratorUseCase;

    @Test
    @DisplayName("Admin create returns 201 and the id")
    void adminCreateReturns201AndTheId() throws Exception {
        when(createCuratorUseCase.create("Ada", "ada@voy.test", "Curator1!")).thenReturn(12L);

        mockMvc.perform(
                        post("/v1/admin/curators")
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Ada\",\"email\":\"ada@voy.test\",\"password\":\"Curator1!\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(12))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    @DisplayName("Missing token returns 401")
    void missingTokenReturns401() throws Exception {
        when(createCuratorUseCase.create("Ada", "ada@voy.test", "Curator1!"))
                .thenThrow(new UnauthenticatedException());

        mockMvc.perform(
                        post("/v1/admin/curators")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Ada\",\"email\":\"ada@voy.test\",\"password\":\"Curator1!\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Non-admin returns 403")
    void nonAdminReturns403() throws Exception {
        when(createCuratorUseCase.create("Ada", "ada@voy.test", "Curator1!"))
                .thenThrow(new ForbiddenException());

        mockMvc.perform(
                        post("/v1/admin/curators")
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Ada\",\"email\":\"ada@voy.test\",\"password\":\"Curator1!\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Invalid curator body without token returns 401")
    void invalidCuratorBodyWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                        post("/v1/admin/curators")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"A\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Invalid curator body returns 422")
    void invalidCuratorBodyReturns422() throws Exception {
        mockMvc.perform(
                        post("/v1/admin/curators")
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"A\"}"))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("Weak curator password returns 422 with the failed rule")
    void weakCuratorPasswordReturns422() throws Exception {
        mockMvc.perform(
                        post("/v1/admin/curators")
                                .header("X-User-Token", userJwt())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"name\":\"Ada\",\"email\":\"ada@voy.test\",\"password\":\"curator-secret\"}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        jsonPath("$.errors.password")
                                .value("Password must contain at least 1 uppercase letter"));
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
