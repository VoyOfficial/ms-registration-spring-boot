package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.config.OpenDataStartupLogger;
import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.HealthEndpoint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class OpenDataHealthPostgresIT {

    private static OverpassStubServer stub;

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        stub =
                new OverpassStubServer(
                        "{\"elements\":[{\"type\":\"node\",\"id\":84001,\"lat\":-29.3746,\"lon\":-50.8764,"
                                + "\"tags\":{\"name\":\"Cafe Health OSM\",\"amenity\":\"cafe\"}}]}");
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
    @Autowired private HealthEndpoint healthEndpoint;
    @Autowired private OpenDataStartupLogger openDataStartupLogger;

    @Test
    @DisplayName("Health openData stays UP and reports OSM count without secrets")
    void healthReportsOsmWithoutSecrets() {
        openDataSyncJob.runAll();
        var health = healthEndpoint.health();
        assertEquals("UP", health.getStatus().getCode());
        var component = healthEndpoint.healthForPath("openData");
        String body = String.valueOf(component);
        assertTrue(body.contains("OSM") || body.contains("osmMode"));
        assertFalse(body.contains("overpass-api.de"));
        assertFalse(body.toLowerCase().contains("password"));
        openDataStartupLogger.onReady();
        assertEquals("LIVE", OpenDataStartupLogger.mode("", true));
        assertEquals("OFF", OpenDataStartupLogger.mode("", false));
    }
}
