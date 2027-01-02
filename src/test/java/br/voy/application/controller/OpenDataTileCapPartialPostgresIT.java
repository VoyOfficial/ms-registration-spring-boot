package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.JobName;
import br.voy.domain.entity.JobRun;
import br.voy.domain.entity.JobTrigger;
import br.voy.domain.service.JobPipelineService;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class OpenDataTileCapPartialPostgresIT {

    private static HttpServer server;
    private static String overpassUrl;
    private static final AtomicInteger placeRequests = new AtomicInteger();

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/api/interpreter",
                exchange -> {
                    String body =
                            URLDecoder.decode(
                                    new String(
                                            exchange.getRequestBody().readAllBytes(),
                                            StandardCharsets.UTF_8),
                                    StandardCharsets.UTF_8);
                    if (body.contains("is_in(")) {
                        exchange.sendResponseHeaders(200, 15);
                        try (OutputStream out = exchange.getResponseBody()) {
                            out.write("{\"elements\":[]}".getBytes(StandardCharsets.UTF_8));
                        }
                        return;
                    }
                    int n = placeRequests.incrementAndGet();
                    byte[] bytes =
                            ("{\"elements\":[{\"type\":\"node\",\"id\":"
                                            + (84000 + n)
                                            + ",\"lat\":-27.5,\"lon\":-52.5,\"tags\":{\"name\":\"Cafe Tile "
                                            + n
                                            + "\",\"amenity\":\"cafe\"}}]}")
                                    .getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, bytes.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(bytes);
                    }
                });
        server.start();
        overpassUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/api/interpreter";
        registry.add("voy.opendata.osm.uri", () -> "");
        registry.add("voy.opendata.fsq-os.uri", () -> "");
        registry.add("voy.opendata.cadastur.uri", () -> "");
        registry.add("voy.opendata.live-enabled", () -> "true");
        registry.add("voy.opendata.max-tiles", () -> "4");
        registry.add("voy.opendata.overpass-url", () -> overpassUrl);
        registry.add("voy.jobs.enabled", () -> "false");
        registry.add("voy.jobs.catch-up-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @AfterAll
    static void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JobPipelineService jobPipelineService;

    @Test
    @DisplayName("Bbox above the tile cap persists read tiles and records a partial error")
    void overCapPersistsReadTilesAndPartialError() {
        // cenary
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, centroid_latitude, centroid_longitude, polygon_geojson, buffer_km, default_radius_km) "
                        + "VALUES ('tile-cap', 'Tile Cap', -27.5, -52.5, "
                        + "'{\"type\":\"Polygon\",\"coordinates\":[[[-55.0,-30.0],[-50.0,-30.0],[-50.0,-25.0],[-55.0,-25.0],[-55.0,-30.0]]]}', 0, 10)");

        // action
        JobRun run = jobPipelineService.execute(JobName.PIPELINE, JobTrigger.ADMIN, false, null);

        // validation
        assertEquals("SUCCEEDED", run.getStatus().name());
        assertEquals("open data tile cap exceeded", run.getErrorMessage());
        assertTrue(placeRequests.get() >= 4);
        assertTrue(
                jdbcTemplate.queryForObject(
                                "SELECT COUNT(*) FROM registration.place WHERE origin = 'OSM' AND name LIKE 'Cafe Tile %'",
                                Integer.class)
                        >= 4);
        assertEquals(
                "open data tile cap exceeded",
                jdbcTemplate.queryForObject(
                        "SELECT error_message FROM registration.job_run WHERE id = ?",
                        String.class,
                        run.getId()));
    }
}
