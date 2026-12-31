package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.domain.entity.NearbyPlaces;
import br.voy.domain.ports.GooglePlacesPort;
import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import java.util.List;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class DestinationProvisionPostgresIT {

    private static OverpassStubServer stub;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        stub = new OverpassStubServer(multiWaySaoPaulo());
        registry.add("voy.opendata.osm.uri", () -> "");
        registry.add("voy.opendata.fsq-os.uri", () -> "");
        registry.add("voy.opendata.cadastur.uri", () -> "");
        registry.add("voy.opendata.live-enabled", () -> "true");
        registry.add("voy.opendata.overpass-url", stub::url);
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

    @Autowired private MockMvc mockMvc;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private OpenDataSyncJob openDataSyncJob;
    @MockBean private GooglePlacesPort googlePlacesPort;

    @org.junit.jupiter.api.BeforeEach
    void stubGoogle() {
        stub.respond(multiWaySaoPaulo(), 200);
        when(googlePlacesPort.getNearbyPlaces(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
        when(googlePlacesPort.getNearbyPlacesWithoutPhotos(any(), anyInt(), any(), any()))
                .thenReturn(new NearbyPlaces(List.of(), null));
    }

    @Test
    @DisplayName("Sao Paulo coordinate provisions municipality and keeps Gramado seed")
    void saoPauloProvisionsMunicipality() throws Exception {
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559"))
                .andExpect(status().isNoContent());
        int lookups = stub.boundaryRequests();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559"))
                .andExpect(status().isNoContent());
        assertEquals(lookups, stub.boundaryRequests());
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug = 'osm-298285'",
                        Integer.class));
        assertEquals(
                150,
                jdbcTemplate.queryForObject(
                        "SELECT daily_google_calls FROM registration.destination_quota q "
                                + "JOIN registration.destination d ON d.id = q.destination_id WHERE d.slug = 'osm-298285'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug = 'gramado-canela'",
                        Integer.class));
        stub.respond(
                "{\"elements\":[{\"type\":\"node\",\"id\":82001,\"lat\":-23.5614,\"lon\":-46.6559,"
                        + "\"tags\":{\"name\":\"Cafe SP OSM\",\"amenity\":\"cafe\"}}]}",
                200);
        openDataSyncJob.runAll();
        assertTrue(
                jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM registration.place WHERE origin = 'OSM' AND name = 'Cafe SP OSM'",
                                Integer.class)
                        >= 1);
    }

    @Test
    @DisplayName("OSM boundary failure does not create destination or 5xx discover")
    void osmFailureDoesNotBreakDiscover() throws Exception {
        stub.respond("{}", 500);
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-30.0410")
                                .param("longitude", "-51.2229"))
                .andExpect(status().isNoContent());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug LIKE 'osm-%' AND slug <> 'osm-298285'",
                        Integer.class));
    }

    private static String multiWaySaoPaulo() {
        return "{\"elements\":[{\"type\":\"relation\",\"id\":298285,\"tags\":{\"name\":\"Sao Paulo\",\"admin_level\":\"8\"},"
                + "\"bounds\":{\"minlat\":-23.60,\"minlon\":-46.70,\"maxlat\":-23.50,\"maxlon\":-46.60},"
                + "\"members\":["
                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.50,\"lon\":-46.60},{\"lat\":-23.50,\"lon\":-46.70}]},"
                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.60,\"lon\":-46.70},{\"lat\":-23.60,\"lon\":-46.60}]},"
                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.60,\"lon\":-46.60},{\"lat\":-23.50,\"lon\":-46.60}]},"
                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.50,\"lon\":-46.70},{\"lat\":-23.60,\"lon\":-46.70}]}"
                + "]}]}";
    }
}
