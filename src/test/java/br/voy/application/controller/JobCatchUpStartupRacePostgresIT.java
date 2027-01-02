package br.voy.application.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.infrastructure.repository.relational.NearbyV2PostgresSupport;
import com.sun.net.httpserver.HttpServer;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest
class JobCatchUpStartupRacePostgresIT {

    private static HttpServer server;
    private static String overpassUrl;
    private static final CountDownLatch entered = new CountDownLatch(1);
    private static final CountDownLatch release = new CountDownLatch(1);

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) throws Exception {
        NearbyV2PostgresSupport.register(registry);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/api/interpreter",
                exchange -> {
                    entered.countDown();
                    try {
                        release.await(30, TimeUnit.SECONDS);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    byte[] bytes =
                            "{\"elements\":[{\"type\":\"node\",\"id\":85001,\"lat\":-29.3746,\"lon\":-50.8764,\"tags\":{\"name\":\"Cafe Race OSM\",\"amenity\":\"cafe\"}}]}"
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
        registry.add("voy.jobs.enabled", () -> "true");
        registry.add("voy.jobs.catch-up-enabled", () -> "true");
    }

    static {
        NearbyV2PostgresSupport.recreateAndMigrate();
    }

    @AfterAll
    static void stop() {
        release.countDown();
        if (server != null) {
            server.stop(0);
        }
    }

    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("Live catch-up stays RUNNING and keeps the lock while the pipeline executes")
    void runningCatchUpIsNotMarkedStale() throws Exception {
        assertTrue(entered.await(15, TimeUnit.SECONDS));
        Thread.sleep(500);
        assertEquals(
                "RUNNING",
                jdbcTemplate.queryForObject(
                        "SELECT status FROM registration.job_run WHERE job_name = 'PIPELINE' AND trigger = 'CATCH_UP' ORDER BY id DESC LIMIT 1",
                        String.class));
        assertEquals(
                1,
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.job_lock WHERE lock_name = 'jobs' AND locked_until > NOW()",
                        Integer.class));
        release.countDown();
        boolean succeeded = false;
        for (int i = 0; i < 40; i++) {
            Integer count =
                    jdbcTemplate.queryForObject(
                            "SELECT COUNT(*) FROM registration.job_run WHERE job_name = 'PIPELINE' AND trigger = 'CATCH_UP' AND status = 'SUCCEEDED'",
                            Integer.class);
            if (count != null && count > 0) {
                succeeded = true;
                break;
            }
            Thread.sleep(250);
        }
        assertTrue(succeeded);
    }
}
