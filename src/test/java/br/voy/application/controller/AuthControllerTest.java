package br.voy.application.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.exception.InvalidCredentialsException;
import br.voy.domain.exception.TooManyLoginAttemptsException;
import br.voy.domain.usecase.LoginUseCase;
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
class AuthControllerTest {

    @Autowired MockMvc mockMvc;

    @MockBean LoginUseCase loginUseCase;

    @Test
    @DisplayName("Valid login returns the token")
    void validLoginReturnsTheToken() throws Exception {
        when(loginUseCase.login(eq("ada@voy.test"), eq("secret-pass"), any()))
                .thenReturn("jwt-token");

        mockMvc.perform(
                        post("/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ada@voy.test\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("jwt-token"))
                .andExpect(header().doesNotExist("X-User-Token"))
                .andExpect(header().doesNotExist("Authorization"));
    }

    @Test
    @DisplayName("Invalid credentials return 401")
    void invalidCredentialsReturn401() throws Exception {
        when(loginUseCase.login(eq("ada@voy.test"), eq("wrong-pass"), any()))
                .thenThrow(new InvalidCredentialsException());

        mockMvc.perform(
                        post("/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ada@voy.test\",\"password\":\"wrong-pass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(header().doesNotExist("X-User-Token"));
    }

    @Test
    @DisplayName("Invalid login body returns 422")
    void invalidLoginBodyReturns422() throws Exception {
        mockMvc.perform(
                        post("/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(header().doesNotExist("X-User-Token"));
    }

    @Test
    @DisplayName("Too many login attempts return 429 and Retry-After")
    void tooManyLoginAttemptsReturn429() throws Exception {
        when(loginUseCase.login(eq("ada@voy.test"), eq("secret-pass"), any()))
                .thenThrow(new TooManyLoginAttemptsException(42));

        mockMvc.perform(
                        post("/v1/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"email\":\"ada@voy.test\",\"password\":\"secret-pass\"}"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", "42"))
                .andExpect(jsonPath("$.message").value("Too many attempts. Try again later."))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(header().doesNotExist("X-User-Token"));
    }
}
