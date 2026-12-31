package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
class OpenDataLiveOsmPostgresIT {

    private static OverpassStubServer stub;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        stub =
                new OverpassStubServer(
                        "{\"elements\":[{\"type\":\"node\",\"id\":81001,\"lat\":-29.3746,\"lon\":-50.8764,"
                                + "\"tags\":{\"name\":\"Cafe Live OSM\",\"amenity\":\"cafe\"}}]}");
        registry.add("voy.opendata.osm.uri", () -> "");
        registry.add("voy.opendata.fsq-os.uri", () -> "");
        registry.add("voy.opendata.cadastur.uri", () -> "");
        registry.add("voy.opendata.live-enabled", () -> "true");
        registry.add("voy.opendata.overpass-url", stub::url);
        registry.add("voy.jobs.enabled", () -> "false");
        registry.add("voy.jobs.catch-up-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @AfterAll
    static void stopStub() {
        if (stub != null) {
            stub.stop();
        }
    }

    @Autowired private OpenDataSyncJob openDataSyncJob;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private org.springframework.test.web.servlet.MockMvc mockMvc;

    @Test
    @DisplayName("Live OSM ingest uses destination bbox and discover shows OSM origin")
    void liveOsmUsesBboxAndDiscoverShowsOsm() throws Exception {
        int first = openDataSyncJob.runAll();
        assertTrue(first >= 1);
        for (String body : stub.bodies()) {
            if (body.contains("is_in(")) {
                continue;
            }
            assertTrue(body.contains("-29."));
            assertFalse(body.contains("-90,-180,90,180"));
            assertFalse(body.contains("-90.0,-180.0,90.0,180.0"));
            assertTrue(body.contains("out center"));
        }
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'OSM' AND name = 'Cafe Live OSM'",
                        Integer.class));
        int second = openDataSyncJob.runAll();
        assertEquals(0, second);
        MvcResult result =
                mockMvc.perform(
                                get("/v1/places/discover")
                                        .param("latitude", "-29.3746")
                                        .param("longitude", "-50.8764"))
                        .andExpect(status().isOk())
                        .andReturn();
        assertTrue(result.getResponse().getContentAsString().contains("\"origin\":\"OSM\""));
    }
}
