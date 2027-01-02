package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class NearbyV2V1FlagHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.places.v2.nearby-enabled", () -> "true");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName(
            "V1 nearby keeps 400 DefaultResponse, 5 km default, and pagination when the flag is on")
    void v1ContractHoldsWhenNearbyFlagIsOn() throws Exception {
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-28.400")
                                .param("longitude", "-50.100")
                                .param("nextPageToken", "not-a-token"))
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "The pagination token is invalid or expired. Start again without nextPageToken."));

        insertPlace("Inside Five Km", -28.4404, -50.100, true, false, 0.9);
        insertPlace("Outside Five Km", -28.4540, -50.100, true, false, 0.8);
        MvcResult nearby =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-28.400")
                                        .param("longitude", "-50.100"))
                        .andExpect(status().isOk())
                        .andReturn();
        String body = nearby.getResponse().getContentAsString();
        assertTrue(body.contains("Inside Five Km"));
        assertFalse(body.contains("Outside Five Km"));

        for (int i = 0; i < 21; i++) {
            insertPlace("Flag Page " + i, -28.410 - (i * 0.0001), -50.110, false, false, null);
        }
        MvcResult first =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-28.410")
                                        .param("longitude", "-50.110")
                                        .param("radius", "5000"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.nextPageToken").isNotEmpty())
                        .andReturn();
        String token =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(first.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        mockMvc.perform(
                        get("/v1/places")
                                .param("latitude", "-28.410")
                                .param("longitude", "-50.110")
                                .param("radius", "5000")
                                .param("nextPageToken", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.places").isArray());

        insertPlace("Flag Closer Non Local", -28.501, -50.200, false, false, null);
        insertPlace("Flag Farther Local", -28.530, -50.200, true, false, 0.910);
        MvcResult ranked =
                mockMvc.perform(
                                get("/v1/places")
                                        .param("latitude", "-28.500")
                                        .param("longitude", "-50.200")
                                        .param("radius", "5000"))
                        .andExpect(status().isOk())
                        .andReturn();
        String rankedBody = ranked.getResponse().getContentAsString();
        assertTrue(
                rankedBody.indexOf("Flag Farther Local")
                        < rankedBody.indexOf("Flag Closer Non Local"));
    }
}
