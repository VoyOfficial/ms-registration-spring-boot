package br.voy.infrastructure.ingestion;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

public final class OverpassStubServer {

    private final HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>("");
    private volatile String response;
    private volatile int status = 200;

    public OverpassStubServer(String response) throws IOException {
        this.response = response;
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext(
                "/api/interpreter",
                exchange -> {
                    lastBody.set(
                            new String(
                                    exchange.getRequestBody().readAllBytes(),
                                    StandardCharsets.UTF_8));
                    byte[] bytes = this.response.getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(this.status, bytes.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(bytes);
                    }
                });
        server.start();
    }

    public String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/interpreter";
    }

    public String lastBody() {
        return lastBody.get();
    }

    public void respond(String body, int status) {
        this.response = body;
        this.status = status;
    }

    public void stop() {
        server.stop(0);
    }
}
