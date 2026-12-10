package br.voy.application.controller.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.module.paramnames.ParameterNamesModule;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class NearbyPlacesResponseTest {

    private ObjectMapper mapper;

    @BeforeEach
    void setUp() {
        mapper =
                new ObjectMapper()
                        .registerModule(new ParameterNamesModule())
                        .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    @Test
    @DisplayName("Should expose nextPageToken and keep nextTokenPage as the same alias")
    void shouldExposeNextPageTokenAndDeprecatedAlias() throws Exception {
        NearbyPlacesResponse response = new NearbyPlacesResponse(List.of(), "page-2");

        JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

        assertEquals("page-2", json.path("nextPageToken").asText());
        assertEquals("page-2", json.path("nextTokenPage").asText());
        assertEquals(response.getNextPageToken(), response.getNextTokenPage());
    }

    @Test
    @DisplayName("Should omit both token fields when there is no next page")
    void shouldOmitBothTokenFieldsWhenAbsent() throws Exception {
        NearbyPlacesResponse response = new NearbyPlacesResponse(List.of(), null);

        JsonNode json = mapper.readTree(mapper.writeValueAsString(response));

        assertFalse(json.has("nextPageToken"));
        assertFalse(json.has("nextTokenPage"));
        assertNull(response.getNextPageToken());
        assertNull(response.getNextTokenPage());
    }

    @Test
    @DisplayName("Should read a payload that still uses nextTokenPage")
    void shouldDeserializeLegacyNextTokenPage() throws Exception {
        String json = "{\"places\":[],\"nextTokenPage\":\"legacy-token\"}";

        NearbyPlacesResponse response = mapper.readValue(json, NearbyPlacesResponse.class);

        assertEquals("legacy-token", response.getNextPageToken());
        assertEquals("legacy-token", response.getNextTokenPage());
    }

    @Test
    @DisplayName("Should read a payload that only uses nextPageToken")
    void shouldDeserializeNextPageTokenAlone() throws Exception {
        String json = "{\"places\":[],\"nextPageToken\":\"page-2\"}";

        NearbyPlacesResponse response = mapper.readValue(json, NearbyPlacesResponse.class);

        assertEquals("page-2", response.getNextPageToken());
        assertEquals("page-2", response.getNextTokenPage());
    }

    @Test
    @DisplayName("Should prefer nextPageToken when both names are present")
    void shouldPreferNextPageTokenWhenBothNamesArePresent() throws Exception {
        String json =
                "{\"places\":[],\"nextPageToken\":\"canonical\",\"nextTokenPage\":\"legacy\"}";

        NearbyPlacesResponse response = mapper.readValue(json, NearbyPlacesResponse.class);

        assertEquals("canonical", response.getNextPageToken());
        assertEquals("canonical", response.getNextTokenPage());
    }

    @Test
    @DisplayName("Should read a payload that contains both token names")
    void shouldDeserializeBothTokenNames() throws Exception {
        String json = "{\"places\":[],\"nextPageToken\":\"page-2\",\"nextTokenPage\":\"page-2\"}";

        NearbyPlacesResponse response = mapper.readValue(json, NearbyPlacesResponse.class);

        assertEquals("page-2", response.getNextPageToken());
        assertEquals("page-2", response.getNextTokenPage());
    }
}
