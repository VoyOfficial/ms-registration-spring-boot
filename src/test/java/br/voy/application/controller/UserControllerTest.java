package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.UserDatas;
import br.voy.application.controller.request.UserRequest;
import br.voy.application.controller.response.UserResponse;
import br.voy.domain.exception.TooManySignupAttemptsException;
import br.voy.domain.exception.UserNotFoundException;
import br.voy.domain.repository.UserRepository;
import br.voy.domain.service.GetUserService;
import br.voy.domain.service.UserRegistryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@SpringBootTest
@AutoConfigureMockMvc
class UserControllerTest {

    private final String URL = "/v1/users";

    @Autowired MockMvc mockMvc;

    @MockBean UserRepository userRepository;

    @MockBean UserRegistryService registryService;

    @MockBean GetUserService getUserService;

    @Autowired ObjectMapper objectMapper;

    @Value("${user.not.found.default.message}")
    private String defaultMessage;

    @Test
    @DisplayName("Must to Registry User")
    void mustToRegistryUser() throws Exception {

        // scenario
        var userID = UserDatas.ID;
        var userRequest = UserDatas.makeAnUserRequest();
        var userRequestJson = objectMapper.writeValueAsString(userRequest);
        var expectedLocationHeader = "http://localhost/v1/users/" + userID;

        doReturn(userID).when(registryService).registry(any(), any());

        // action - validation
        var mvcResult =
                mockMvc.perform(
                                post(URL)
                                        .content(userRequestJson)
                                        .contentType(MediaType.APPLICATION_JSON))
                        .andExpect(status().isCreated())
                        .andReturn();

        String locationHeader = mvcResult.getResponse().getHeader("Location");

        assertEquals(expectedLocationHeader, locationHeader);
    }

    @Test
    @DisplayName("Don't should to Registry User with invalid datas")
    void dontShouldToRegistryUser() throws Exception {

        // scenario
        var userRequest = UserRequest.builder().build();
        var userRequestJson = objectMapper.writeValueAsString(userRequest);

        // action - validation
        mockMvc.perform(post(URL).content(userRequestJson).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(422))
                .andExpect(MockMvcResultMatchers.jsonPath("$.error").value("Validation"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.message").value("Validation Error"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.path").value("/v1/users"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.errors.email").value("must not be blank"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.errors.password")
                                .value("must not be blank"));
    }

    @Test
    @DisplayName("Don't should to Registry User with a weak password")
    void dontShouldToRegistryUserWithAWeakPassword() throws Exception {
        var userRequest = UserDatas.makeAnUserRequest();
        userRequest.setPassword("secret-pass");
        var userRequestJson = objectMapper.writeValueAsString(userRequest);

        mockMvc.perform(post(URL).content(userRequestJson).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.errors.password")
                                .value("Password must contain at least 1 uppercase letter"));
    }

    @Test
    @DisplayName("Must to Get an User by ID")
    void mustToGetAnUserById() throws Exception {

        // scenario
        var userId = UserDatas.ID;
        var userDomain = UserDatas.makeAnUserDomain(userId);
        var expectedUserResponse = new UserResponse(userDomain);

        doReturn(userDomain).when(getUserService).getUserById(userId);

        // action
        var responseString =
                mockMvc.perform(get(URL + "/" + userId).contentType(MediaType.APPLICATION_JSON))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();

        UserResponse userResponse = objectMapper.readValue(responseString, UserResponse.class);

        // validation
        assertEquals(expectedUserResponse, userResponse);
    }

    @Test
    @DisplayName("Don't should to Get an User by ID when User not found")
    void dontShouldToGetAnUserByIdWhenUserNotExists() throws Exception {

        // scenario
        var userId = UserDatas.ID;

        var userNotfoundException = new UserNotFoundException(defaultMessage);

        doThrow(userNotfoundException).when(getUserService).getUserById(userId);

        // action / validation
        mockMvc.perform(get(URL + "/" + userId).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isNotFound())
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.status")
                                .value(HttpStatus.NOT_FOUND.value()))
                .andExpect(MockMvcResultMatchers.jsonPath("$.error").value("User Not Found"))
                .andExpect(MockMvcResultMatchers.jsonPath("$.message").value("User not found."))
                .andExpect(MockMvcResultMatchers.jsonPath("$.path").value("/v1/users/" + userId))
                .andExpect(MockMvcResultMatchers.jsonPath("$.errors").isEmpty());
    }

    @Test
    @DisplayName("Don't should to Get an User by ID when ID is invalid")
    void dontShouldToGetAnUserByIdWhenIdIsInvalid() throws Exception {

        // scenario
        var invalidId = "id";

        MvcResult result =
                mockMvc.perform(get(URL + "/" + invalidId).contentType(MediaType.APPLICATION_JSON))
                        .andReturn(); // Captura o resultado da requisição

        // action / validation
        mockMvc.perform(get(URL + "/" + invalidId).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(MockMvcResultMatchers.jsonPath("$.status").value(400))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.error")
                                .value("Invalid ID - Should be only numbers"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.message")
                                .value("For input string: " + invalidId))
                .andExpect(MockMvcResultMatchers.jsonPath("$.path").value("/v1/users/" + invalidId))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.errors.userId")
                                .value("Should be a number"));
    }

    @Test
    @DisplayName("Too many signup attempts return 429 and Retry-After")
    void tooManySignupAttemptsReturn429() throws Exception {
        var userRequest = UserDatas.makeAnUserRequest();
        var userRequestJson = objectMapper.writeValueAsString(userRequest);
        doThrow(new TooManySignupAttemptsException(30))
                .when(registryService)
                .registry(any(), any());

        mockMvc.perform(post(URL).content(userRequestJson).contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isTooManyRequests())
                .andExpect(MockMvcResultMatchers.header().string("Retry-After", "30"))
                .andExpect(
                        MockMvcResultMatchers.jsonPath("$.message")
                                .value("Too many signup attempts. Try again later."));
    }
}
