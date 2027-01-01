package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.job.OpenDataSyncJob;
import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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

    private static final Pattern BBOX =
            Pattern.compile(
                    "\\((-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)\\)");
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
                    byte[] bytes;
                    if (body.contains("is_in(")) {
                        bytes = "{\"elements\":[]}".getBytes(StandardCharsets.UTF_8);
                    } else {
                        bytes = denseTile(body, placeRequests.incrementAndGet());
                    }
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

    @Autowired private OpenDataSyncJob openDataSyncJob;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Dense Sao Paulo tiles persist an OSM place at the city center")
    void denseSaoPauloTilesPersistCenterPlace() {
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
        assertTrue(placeRequests.get() >= 30);
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'OSM' AND name = 'Cafe Sao Paulo OSM'",
                        Integer.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.place WHERE origin = 'OSM' AND latitude = -23.5505 AND longitude = -46.6333",
                        Integer.class));
    }

    private static byte[] denseTile(String query, int tile) {
        Matcher matcher = BBOX.matcher(query);
        double south = -23.55;
        double west = -46.63;
        double north = -23.55;
        double east = -46.63;
        if (matcher.find()) {
            south = Double.parseDouble(matcher.group(1));
            west = Double.parseDouble(matcher.group(2));
            north = Double.parseDouble(matcher.group(3));
            east = Double.parseDouble(matcher.group(4));
        }
        boolean center =
                south <= -23.5505 && -23.5505 <= north && west <= -46.6333 && -46.6333 <= east;
        double lat = (south + north) / 2d;
        double lon = (west + east) / 2d;
        StringBuilder json = new StringBuilder("{\"elements\":[");
        for (int i = 0; i < 250; i++) {
            if (i > 0) {
                json.append(',');
            }
            long id = tile * 1000L + i;
            if (center && i == 0) {
                json.append(
                        "{\"type\":\"node\",\"id\":83001,\"lat\":-23.5505,\"lon\":-46.6333,"
                                + "\"tags\":{\"name\":\"Cafe Sao Paulo OSM\",\"amenity\":\"cafe\"}}");
                continue;
            }
            json.append("{\"type\":\"node\",\"id\":")
                    .append(id)
                    .append(",\"lat\":")
                    .append(lat)
                    .append(",\"lon\":")
                    .append(lon)
                    .append(",\"tags\":{\"name\":\"Dense ")
                    .append(id)
                    .append("\",\"amenity\":\"cafe\"}}");
        }
        json.append("]}");
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }
}
