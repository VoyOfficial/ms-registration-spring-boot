package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
@AutoConfigureMockMvc
class DestinationProvisionPostgresIT extends NearbyV2HttpPostgresFixture {

    private static HttpServer server;
    private static String overpassUrl;
    private static final AtomicInteger boundaryRequests = new AtomicInteger();
    private static final CountDownLatch entered = new CountDownLatch(1);
    private static final CountDownLatch release = new CountDownLatch(1);
    private static volatile boolean blockBoundary;
    private static volatile int boundaryStatus = 200;
    private static volatile String boundaryBody = multiWaySaoPaulo();
    private static volatile String placeBody =
            "{\"elements\":[{\"type\":\"node\",\"id\":82001,\"lat\":-23.5614,\"lon\":-46.6559,"
                    + "\"tags\":{\"name\":\"Cafe SP OSM\",\"amenity\":\"cafe\"}}]}";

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
                    int status = 200;
                    if (body.contains("is_in(")) {
                        boundaryRequests.incrementAndGet();
                        if (blockBoundary) {
                            entered.countDown();
                            try {
                                release.await(10, TimeUnit.SECONDS);
                            } catch (InterruptedException ex) {
                                Thread.currentThread().interrupt();
                            }
                        }
                        status = boundaryStatus;
                        bytes = boundaryBody.getBytes(StandardCharsets.UTF_8);
                    } else {
                        bytes = placeBody.getBytes(StandardCharsets.UTF_8);
                    }
                    exchange.sendResponseHeaders(status, bytes.length);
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
        registry.add("voy.jobs.catch-up-enabled", () -> "false");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @AfterAll
    static void stopStub() {
        release.countDown();
        if (server != null) {
            server.stop(0);
        }
    }

    @org.junit.jupiter.api.BeforeEach
    void resetBoundaryStub() {
        blockBoundary = false;
        boundaryStatus = 200;
        boundaryBody = multiWaySaoPaulo();
        jdbcTemplate.update(
                "UPDATE registration.place SET destination_id = NULL WHERE destination_id IN (SELECT id FROM registration.destination WHERE slug LIKE 'osm-%')");
        jdbcTemplate.update(
                "DELETE FROM registration.destination_quota WHERE destination_id IN (SELECT id FROM registration.destination WHERE slug LIKE 'osm-%')");
        jdbcTemplate.update("DELETE FROM registration.destination WHERE slug LIKE 'osm-%'");
    }

    @Test
    @DisplayName("Unauthenticated discover does not provision or call Overpass")
    void unauthenticatedDiscoverDoesNotProvision() throws Exception {
        // cenary
        int before = boundaryRequests.get();

        // action
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559"))
                .andExpect(status().isNoContent());
        Thread.sleep(400);

        // validation
        assertEquals(before, boundaryRequests.get());
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug = 'osm-298285'",
                        Integer.class));
    }

    @Test
    @DisplayName("Authenticated discover returns before Overpass municipality lookup finishes")
    void authenticatedDiscoverDoesNotWaitForOverpass() throws Exception {
        // cenary
        blockBoundary = true;
        Long userId = insertUser("Provision User", "54000000000891", "10987654391");

        // action
        long started = System.currentTimeMillis();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559")
                                .header("X-User-Token", jwt(userId)))
                .andExpect(status().isNoContent());
        long elapsed = System.currentTimeMillis() - started;

        // validation
        assertTrue(elapsed < 2000);
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug = 'osm-298285'",
                        Integer.class));
        assertTrue(entered.await(5, TimeUnit.SECONDS));
        release.countDown();
        waitForDestination("osm-298285");
    }

    @Test
    @DisplayName("Sao Paulo coordinate provisions municipality and keeps Gramado seed")
    void saoPauloProvisionsMunicipality() throws Exception {
        // cenary
        Long userId = insertUser("Provision User Two", "54000000000892", "10987654392");

        // action
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559")
                                .header("X-User-Token", jwt(userId)))
                .andExpect(status().isNoContent());
        waitForDestination("osm-298285");
        int lookups = boundaryRequests.get();
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-23.5614")
                                .param("longitude", "-46.6559")
                                .header("X-User-Token", jwt(userId)))
                .andExpect(status().isNoContent());

        // validation
        assertEquals(lookups, boundaryRequests.get());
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
        // cenary
        boundaryStatus = 500;
        boundaryBody = "{}";
        Long userId = insertUser("Provision User Three", "54000000000893", "10987654393");

        // action
        mockMvc.perform(
                        get("/v1/places/discover")
                                .param("latitude", "-30.0410")
                                .param("longitude", "-51.2229")
                                .header("X-User-Token", jwt(userId)))
                .andExpect(status().isNoContent());
        Thread.sleep(800);

        // validation
        assertEquals(
                0,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.destination WHERE slug LIKE 'osm-%' AND slug <> 'osm-298285'",
                        Integer.class));
    }

    private void waitForDestination(String slug) throws InterruptedException {
        for (int i = 0; i < 40; i++) {
            Integer count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.destination WHERE slug = ?",
                            Integer.class,
                            slug);
            if (count != null && count > 0) {
                return;
            }
            Thread.sleep(250);
        }
        throw new AssertionError("destination " + slug + " was not provisioned");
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
