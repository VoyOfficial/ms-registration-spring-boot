package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.domain.utils.PaginationTokenEncoder;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(
        properties = {
            "voy.security.require-api-token=false",
            "voy.security.admin.email=admin@voy.test",
            "voy.security.admin.initial-password=Admin1!pass",
            "voy.security.jwt.hmac-secret=voy-jwt-hmac-secret-test-32bytes",
            "spring.autoconfigure.exclude=org.springframework.boot.autoconfigure.groovy.template.GroovyTemplateAutoConfiguration"
        })
@AutoConfigureMockMvc
class InvalidPageTokenHttpPostgresIT {

    private static final String INVALID_TOKEN_MESSAGE =
            "The pagination token is invalid or expired. Start again without nextPageToken.";
    private static final String LATITUDE = "-29.37855";
    private static final String LONGITUDE = "-50.8744";
    private static final String SEARCH_PLACE = "TokPage86";

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        PostgresItSupport.register(registry, PostgresItSupport.mainUrl());
    }

    @Autowired private MockMvc mockMvc;

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private ObjectMapper objectMapper;

    @MockBean private GooglePlacesPort googlePlacesPort;

    @BeforeEach
    void seed() {
        when(googlePlacesPort.textSearch(anyString(), any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        jdbcTemplate.update("DELETE FROM registration.place WHERE name LIKE ?", SEARCH_PLACE + "%");
        for (int i = 1; i <= 21; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.place "
                            + "(name, google_place_id, address, city, latitude, longitude, status,"
                            + " origin, visibility, google_types) "
                            + "VALUES (?, ?, 'Rua', 'Gramado', ?, ?, TRUE, 'GOOGLE', 'PUBLISHED',"
                            + " 'restaurant')",
                    SEARCH_PLACE + " Place " + i,
                    "ChIJTokPage86" + i,
                    -29.37855 + (i * 0.0001),
                    -50.8744);
        }
        clearInvocations(googlePlacesPort);
    }

    @Test
    void recommendationsInvalidTokenReturns400() throws Exception {
        mockMvc.perform(recommendations("invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE))
                .andExpect(jsonPath("$.places").doesNotExist());
    }

    @Test
    void searchInvalidTokenReturns400() throws Exception {
        mockMvc.perform(search("invalido"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE))
                .andExpect(jsonPath("$.places").doesNotExist());
        verify(googlePlacesPort, never()).textSearch(anyString(), any(), anyInt(), any(), any());
    }

    @Test
    void malformedUnsignedAndTamperedTokensReturn400() throws Exception {
        String unsigned =
                Base64.getUrlEncoder()
                        .withoutPadding()
                        .encodeToString("100".getBytes(StandardCharsets.UTF_8));
        String signed = PaginationTokenEncoder.encode(5);
        String tampered = signed.substring(0, signed.length() - 2) + "xx";

        for (String token : List.of("invalido", unsigned, tampered)) {
            mockMvc.perform(recommendations(token)).andExpect(status().isBadRequest());
            mockMvc.perform(search(token)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void blankOrMissingTokenKeepsFirstPage() throws Exception {
        assertEquals(
                200, mockMvc.perform(recommendations(null)).andReturn().getResponse().getStatus());
        assertEquals(
                200, mockMvc.perform(recommendations("")).andReturn().getResponse().getStatus());
        mockMvc.perform(recommendations(" ")).andExpect(status().isOk());

        assertEquals(200, mockMvc.perform(search(null)).andReturn().getResponse().getStatus());
        assertEquals(200, mockMvc.perform(search("")).andReturn().getResponse().getStatus());
        mockMvc.perform(search(" ")).andExpect(status().isOk());
    }

    @Test
    void validHmacTokenReturnsSecondPage() throws Exception {
        MvcResult firstRecommendations =
                mockMvc.perform(recommendations(null)).andExpect(status().isOk()).andReturn();
        String recommendationsToken = nextPageToken(firstRecommendations);
        assertNotNull(recommendationsToken);
        assertFalse(recommendationsToken.isBlank());
        mockMvc.perform(recommendations(recommendationsToken)).andExpect(status().isOk());

        MvcResult firstSearch =
                mockMvc.perform(search(null)).andExpect(status().isOk()).andReturn();
        String searchToken = nextPageToken(firstSearch);
        assertNotNull(searchToken);
        assertFalse(searchToken.isBlank());
        mockMvc.perform(search(searchToken)).andExpect(status().isOk());
    }

    @Test
    void nearbyStays400AndDiscoverStays422() throws Exception {
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", LATITUDE)
                                .param("longitude", LONGITUDE)
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(INVALID_TOKEN_MESSAGE));
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", LATITUDE)
                                .param("longitude", LONGITUDE)
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isUnprocessableEntity());
    }

    private MockHttpServletRequestBuilder recommendations(String nextPageToken) {
        MockHttpServletRequestBuilder request =
                get("/v1/places/recommendations")
                        .param("latitude", LATITUDE)
                        .param("longitude", LONGITUDE);
        if (nextPageToken != null) {
            request.param("nextPageToken", nextPageToken);
        }
        return request;
    }

    private MockHttpServletRequestBuilder search(String nextPageToken) {
        MockHttpServletRequestBuilder request =
                post("/v1/places/search")
                        .contentType(MediaType.APPLICATION_JSON)
                        .param("place", SEARCH_PLACE)
                        .param("latitude", LATITUDE)
                        .param("longitude", LONGITUDE);
        if (nextPageToken != null) {
            request.param("nextPageToken", nextPageToken);
        }
        return request;
    }

    private String nextPageToken(MvcResult result) throws Exception {
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        JsonNode token = body.get("nextPageToken");
        if (token == null || token.isNull()) {
            token = body.get("nextTokenPage");
        }
        return token == null || token.isNull() ? null : token.asText();
    }
}
