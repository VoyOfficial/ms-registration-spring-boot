package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.config.OpenDataStartupLogger;
import br.voy.infrastructure.ingestion.OverpassStubServer;
import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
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
        assertEquals("UP", healthEndpoint.health().getStatus().getCode());
        Health component = (Health) healthEndpoint.healthForPath("openData");
        assertEquals("UP", component.getStatus().getCode());
        assertEquals(Boolean.FALSE, component.getDetails().get("jobsEnabled"));
        assertEquals("LIVE", component.getDetails().get("osmMode"));
        assertEquals("OFF", component.getDetails().get("fsqMode"));
        assertEquals("OFF", component.getDetails().get("cadasturMode"));
        @SuppressWarnings("unchecked")
        Map<String, Integer> origins = (Map<String, Integer>) component.getDetails().get("origins");
        assertTrue(origins.get("OSM") > 0);
        String body = String.valueOf(component.getDetails());
        assertFalse(body.contains("overpass-api.de"));
        assertFalse(body.toLowerCase().contains("password"));
        Logger logger = (Logger) LoggerFactory.getLogger(OpenDataStartupLogger.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        openDataStartupLogger.onReady();
        String logs =
                appender.list.stream()
                        .map(ILoggingEvent::getFormattedMessage)
                        .reduce("", (left, right) -> left + " " + right);
        assertTrue(
                logs.contains(
                        "OPEN DATA STARTUP - jobs off live true osm LIVE fsq OFF cadastur OFF pipelineFresh false lastPipeline none"));
        assertTrue(logs.contains("OPEN DATA STARTUP - pipeline stale"));
        assertFalse(logs.contains("overpass-api.de"));
        logger.detachAppender(appender);
    }
}
