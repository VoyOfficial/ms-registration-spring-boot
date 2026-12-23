package br.voy.application.controller;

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
class DiscoverSnapshotDisabledHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.places.discover.snapshot-max", () -> "0");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Test
    @DisplayName("Discover page one stays 200 without a token when snapshots cannot be stored")
    void pageOneReturnsWithoutTokenWhenSnapshotsAreDisabled() throws Exception {
        for (int i = 0; i < 21; i++) {
            insertPlace("No Snap " + i, -29.260 - (i * 0.0001), -50.760, true, false, 0.9);
        }
        MvcResult page =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.260")
                                        .param("longitude", "-50.760")
                                        .param("radius", "2000"))
                        .andExpect(status().isOk())
                        .andExpect(jsonPath("$.places.length()").value(20))
                        .andReturn();
        String nextPageToken =
                new com.fasterxml.jackson.databind.ObjectMapper()
                        .readTree(page.getResponse().getContentAsString())
                        .path("nextPageToken")
                        .asText();
        assertTrue(
                nextPageToken == null || nextPageToken.isBlank() || "null".equals(nextPageToken));
    }
}
