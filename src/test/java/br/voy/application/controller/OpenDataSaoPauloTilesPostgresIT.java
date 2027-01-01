package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class OpenDataSaoPauloTilesPostgresIT {

    private static OverpassStubServer stub;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        stub =
                new OverpassStubServer(
                        "{\"elements\":[{\"type\":\"node\",\"id\":83001,\"lat\":-23.5505,\"lon\":-46.6333,"
                                + "\"tags\":{\"name\":\"Cafe Sao Paulo OSM\",\"amenity\":\"cafe\"}}]}");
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

    @Test
    @DisplayName("Sao Paulo sized bbox persists OSM places across more than 16 tiles")
    void saoPauloBboxPersistsOsmPlaces() {
        // cenary
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, centroid_latitude, centroid_longitude, polygon_geojson, buffer_km, default_radius_km) "
                        + "VALUES ('sao-paulo', 'Sao Paulo', -23.5505, -46.6333, "
                        + "'{\"type\":\"Polygon\",\"coordinates\":[[[-46.825514,-24.0082209],[-46.3650844,-24.0082209],"
                        + "[-46.3650844,-23.3566039],[-46.825514,-23.3566039],[-46.825514,-24.0082209]]]}', 3, 10)");

        // action
        int created = openDataSyncJob.runAll();

        // validation
        assertTrue(created >= 1);
        assertTrue(stub.requests() > 16);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'OSM' AND name = 'Cafe Sao Paulo OSM'",
                        Integer.class));
    }
}
