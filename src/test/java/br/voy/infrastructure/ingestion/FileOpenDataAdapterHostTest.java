package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class FileOpenDataAdapterHostTest {

    @Test
    @DisplayName("Remote open-data reads reject hosts outside the allowlist")
    void rejectsRemoteHostOutsideAllowlist() {
        OsmExtractAdapter adapter =
                new OsmExtractAdapter("https://example.invalid/places.json", "");

        assertThrows(IllegalStateException.class, adapter::readAll);
    }

    @Test
    @DisplayName("A local open-data file still reads when remote hosts are closed")
    void localFileStillReads() throws Exception {
        var file = java.nio.file.Files.createTempFile("places", ".json");
        java.nio.file.Files.writeString(file, "[]");
        OsmExtractAdapter adapter = new OsmExtractAdapter(file.toString(), "");

        assertEquals(List.of(), adapter.readAll());
        java.nio.file.Files.deleteIfExists(file);
    }

    @Test
    @DisplayName("A redirect from an allowed host to a disallowed host is rejected")
    void rejectsRedirectToDisallowedHost() throws Exception {
        var allowed =
                com.sun.net.httpserver.HttpServer.create(
                        new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        var blocked =
                com.sun.net.httpserver.HttpServer.create(
                        new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        blocked.createContext(
                "/places.json",
                exchange -> {
                    byte[] body = "[]".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        allowed.createContext(
                "/places.json",
                exchange -> {
                    exchange.getResponseHeaders()
                            .add(
                                    "Location",
                                    "http://localhost:"
                                            + blocked.getAddress().getPort()
                                            + "/places.json");
                    exchange.sendResponseHeaders(302, -1);
                    exchange.close();
                });
        allowed.start();
        blocked.start();
        try {
            OsmExtractAdapter adapter =
                    new OsmExtractAdapter(
                            "http://127.0.0.1:" + allowed.getAddress().getPort() + "/places.json",
                            "127.0.0.1");
            assertThrows(IllegalStateException.class, adapter::readAll);
        } finally {
            allowed.stop(0);
            blocked.stop(0);
        }
    }

    @Test
    @DisplayName("A remote open-data read times out instead of waiting forever")
    void remoteReadTimesOut() throws Exception {
        var slow =
                com.sun.net.httpserver.HttpServer.create(
                        new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        slow.createContext(
                "/places.json",
                exchange -> {
                    try {
                        Thread.sleep(12_000L);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    byte[] body = "[]".getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(200, body.length);
                    exchange.getResponseBody().write(body);
                    exchange.close();
                });
        slow.start();
        try {
            OsmExtractAdapter adapter =
                    new OsmExtractAdapter(
                            "http://127.0.0.1:" + slow.getAddress().getPort() + "/places.json",
                            "127.0.0.1");
            long started = System.currentTimeMillis();
            assertThrows(IllegalStateException.class, adapter::readAll);
            assertTrue(System.currentTimeMillis() - started < 12_000L);
        } finally {
            slow.stop(0);
        }
    }
}
