package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class DestinationProvisionCapPostgresIT extends NearbyV2HttpPostgresFixture {

    private static OverpassStubServer stub;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        stub =
                new OverpassStubServer(
                        "{\"elements\":[{\"type\":\"relation\",\"id\":298285,\"tags\":{\"name\":\"Sao Paulo\",\"admin_level\":\"8\"},"
                                + "\"bounds\":{\"minlat\":-23.60,\"minlon\":-46.70,\"maxlat\":-23.50,\"maxlon\":-46.60},"
                                + "\"members\":["
                                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.50,\"lon\":-46.60},{\"lat\":-23.50,\"lon\":-46.70}]},"
                                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.60,\"lon\":-46.70},{\"lat\":-23.60,\"lon\":-46.60}]},"
                                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.60,\"lon\":-46.60},{\"lat\":-23.50,\"lon\":-46.60}]},"
                                + "{\"role\":\"outer\",\"geometry\":[{\"lat\":-23.50,\"lon\":-46.70},{\"lat\":-23.60,\"lon\":-46.70}]}"
                                + "]}]}");
        registry.add("voy.opendata.osm.uri", () -> "");
        registry.add("voy.opendata.fsq-os.uri", () -> "");
        registry.add("voy.opendata.cadastur.uri", () -> "");
        registry.add("voy.opendata.live-enabled", () -> "true");
        registry.add("voy.opendata.overpass-url", stub::url);
        registry.add("voy.opendata.destination-create-daily-max", () -> "1");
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

    @Test
    @DisplayName("Daily global cap refuses a new municipality after the limit")
    void dailyCapRefusesNewMunicipality() throws Exception {
        // cenary
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, centroid_latitude, centroid_longitude, polygon_geojson, buffer_km, default_radius_km, created_at) "
                        + "VALUES ('osm-1', 'Cap Seed', -22.9, -43.2, "
                        + "'{\"type\":\"Polygon\",\"coordinates\":[[[-43.3,-23.0],[-43.1,-23.0],[-43.1,-22.8],[-43.3,-22.8],[-43.3,-23.0]]]}', 3, 10, NOW())");
        Long userId = insertUser("Cap User", "54000000000894", "10987654394");
        int before = stub.boundaryRequests();

        // action
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559")
                                .header("X-User-Token", jwt(userId)))
                .andExpect(status().isNoContent());
        Thread.sleep(500);

        // validation
        assertEquals(before, stub.boundaryRequests());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug = 'osm-298285'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug = 'osm-1'",
                        Integer.class));
    }
}
