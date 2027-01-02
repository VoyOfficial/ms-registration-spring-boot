package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class JobPipelinePartialErrorPostgresIT {

    private static HttpServer server;
    private static String overpassUrl;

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
                    if (body.contains("-23.")) {
                        exchange.sendResponseHeaders(500, -1);
                        exchange.close();
                        return;
                    }
                    byte[] bytes =
                            "{\"elements\":[{\"type\":\"node\",\"id\":86001,\"lat\":-29.3746,\"lon\":-50.8764,\"tags\":{\"name\":\"Cafe Partial OSM\",\"amenity\":\"cafe\"}}]}"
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
    @DisplayName("Pipeline succeeds and keeps the first destination Overpass error")
    void partialDestinationFailureKeepsErrorMessage() {
        jdbcTemplate.update(
                "INSERT INTO registration.destination (slug, name, centroid_latitude, centroid_longitude, polygon_geojson, buffer_km, default_radius_km) "
                        + "VALUES ('osm-partial', 'Partial', -23.55, -46.63, "
                        + "'{\"type\":\"Polygon\",\"coordinates\":[[[-46.70,-23.60],[-46.60,-23.60],[-46.60,-23.50],[-46.70,-23.50],[-46.70,-23.60]]]}', 3, 10)");
        JobRun run = jobPipelineService.execute(JobName.PIPELINE, JobTrigger.ADMIN, false, null);

        assertEquals("SUCCEEDED", run.getStatus().name());
        assertNotNull(run.getErrorMessage());
        assertEquals(
                "SUCCEEDED",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM registration.job_run WHERE id = ?",
                        String.class,
                        run.getId()));
        assertNotNull(
                jdbcTemplate.queryForObject(
                        "SELECT error_message FROM registration.job_run WHERE id = ?",
                        String.class,
                        run.getId()));
    }
}
