package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class DiscoverSnapshotCapHttpPostgresTest extends NearbyV2HttpPostgresFixture {

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        NearbyV2PostgresSupport.register(registry);
        registry.add("voy.places.discover.snapshot-max", () -> "3");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @Value("${voy.places.discover.snapshot-max}")
    private int snapshotMax;

    @Test
    @DisplayName("Discover returns 503 when the configured snapshot cap blocks a next page")
    void snapshotCapReturnsServiceUnavailable() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        for (int i = 0; i < snapshotMax; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES (?, '1', '', NOW() + INTERVAL '1 hour')",
                    "cap-" + i);
        }
        for (int i = 0; i < 21; i++) {
            insertPlace("Cap Place " + i, -29.250 - (i * 0.0001), -50.750, true, false, 0.9);
        }
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-29.250")
                                .param("longitude", "-50.750")
                                .param("radius", "2000"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(
                        jsonPath("$.message")
                                .value(
                                        "Discover pagination is temporarily unavailable because the snapshot store is full. Retry shortly."));
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }

    @Test
    @DisplayName("A full configured snapshot cap still serves a complete first page")
    void snapshotCapAllowsCompleteFirstPage() throws Exception {
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
        for (int i = 0; i < snapshotMax; i++) {
            jdbcTemplate.update(
                    "INSERT INTO registration.discover_snapshot (id, place_ids, last_resort_ids, expires_at) VALUES (?, '1', '', NOW() + INTERVAL '1 hour')",
                    "full-" + i);
        }
        for (int i = 0; i < 20; i++) {
            insertPlace("Cap Complete " + i, -29.180 - (i * 0.0001), -50.680, true, false, 0.9);
        }
        MvcResult page =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.180")
                                        .param("longitude", "-50.680")
                                        .param("radius", "800"))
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
        jdbcTemplate.update("DELETE FROM registration.discover_snapshot");
    }
}
