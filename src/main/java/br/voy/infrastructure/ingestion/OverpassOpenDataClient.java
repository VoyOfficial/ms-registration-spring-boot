package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.GeoPolygon;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OverpassOpenDataClient {

    static final double TILE_DEGREES = 0.12d;
    static final int TILE_ELEMENT_CAP = 250;
    static final int TOTAL_ELEMENT_CAP = 2000;
    static final int DEFAULT_MAX_TILES = 48;

    private final String overpassUrl;
    private final String userAgent;
    private final int timeoutMs;
    private final int maxBytes;
    private final int maxTiles;
    private final String allowedHosts;
    private final ObjectMapper mapper = new ObjectMapper();

    public OverpassOpenDataClient(
            @Value("${voy.opendata.overpass-url:https://overpass-api.de/api/interpreter}")
                    String overpassUrl,
            @Value("${voy.opendata.user-agent:voy-ms-registration}") String userAgent,
            @Value("${voy.opendata.overpass-timeout-ms:25000}") int timeoutMs,
            @Value("${voy.opendata.max-bytes:33554432}") int maxBytes,
            @Value("${voy.opendata.max-tiles:48}") int maxTiles,
            @Value("${voy.opendata.allowed-hosts:}") String allowedHosts) {
        this.overpassUrl = overpassUrl;
        this.userAgent = userAgent;
        this.timeoutMs = timeoutMs;
        this.maxBytes = maxBytes;
        this.maxTiles = maxTiles <= 0 ? DEFAULT_MAX_TILES : maxTiles;
        this.allowedHosts = allowedHosts == null ? "" : allowedHosts;
    }

    public byte[] fetchPlaces(GeoPolygon polygon, double bufferKm) {
        try {
            ObjectNode merged = mapper.createObjectNode();
            ArrayNode elements = merged.putArray("elements");
            forEachPlacePayload(
                    polygon,
                    bufferKm,
                    payload -> {
                        try {
                            JsonNode tileElements = mapper.readTree(payload).path("elements");
                            if (!tileElements.isArray()) {
                                return;
                            }
                            for (JsonNode element : tileElements) {
                                if (elements.size() >= TOTAL_ELEMENT_CAP) {
                                    break;
                                }
                                elements.add(element);
                            }
                        } catch (IOException ex) {
                            throw new IllegalStateException(
                                    "open data file unreadable: overpass", ex);
                        }
                    });
            byte[] payload = mapper.writeValueAsBytes(merged);
            if (payload.length > maxBytes) {
                throw new IllegalStateException("open data file exceeds max bytes");
            }
            return payload;
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: overpass", ex);
        }
    }

    public boolean forEachPlacePayload(
            GeoPolygon polygon, double bufferKm, java.util.function.Consumer<byte[]> tiles) {
        if (polygon == null || polygon.ring().isEmpty()) {
            tiles.accept(emptyPayload());
            return false;
        }
        double[] box = bbox(polygon, bufferKm);
        if (box == null) {
            tiles.accept(emptyPayload());
            return false;
        }
        try {
            List<double[]> boxes = tiles(box);
            int limit = Math.min(boxes.size(), maxTiles);
            int total = 0;
            for (int i = 0; i < limit; i++) {
                if (total >= TOTAL_ELEMENT_CAP) {
                    break;
                }
                byte[] payload = post(placeQuery(boxes.get(i)), timeoutMs);
                tiles.accept(payload);
                JsonNode tileElements = mapper.readTree(payload).path("elements");
                if (tileElements.isArray()) {
                    total += tileElements.size();
                }
            }
            return boxes.size() > maxTiles;
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: overpass", ex);
        }
    }

    public byte[] fetchMunicipality(double latitude, double longitude, int boundaryTimeoutMs) {
        int timeoutSec = Math.max(1, boundaryTimeoutMs / 1000);
        String query =
                "[out:json][timeout:"
                        + timeoutSec
                        + "];is_in("
                        + latitude
                        + ","
                        + longitude
                        + ")->.a;rel(pivot.a)[\"boundary\"=\"administrative\"][\"admin_level\"=\"8\"];out geom;";
        return post(query, boundaryTimeoutMs);
    }

    public String host() {
        try {
            return URI.create(overpassUrl).getHost();
        } catch (RuntimeException ex) {
            return "";
        }
    }

    private String placeQuery(double[] box) {
        int timeoutSec = Math.max(1, timeoutMs / 1000);
        return "[out:json][timeout:"
                + timeoutSec
                + "];("
                + nodeWay("tourism", box)
                + nodeWay("amenity", box)
                + nodeWay("shop", box)
                + ");out center "
                + TILE_ELEMENT_CAP
                + ";";
    }

    private String nodeWay(String key, double[] box) {
        String bbox = box[0] + "," + box[1] + "," + box[2] + "," + box[3];
        return "node[\"name\"][\""
                + key
                + "\"]("
                + bbox
                + ");way[\"name\"][\""
                + key
                + "\"]("
                + bbox
                + ");";
    }

    static double[] bbox(GeoPolygon polygon, double bufferKm) {
        List<double[]> ring = polygon == null ? List.of() : polygon.ring();
        if (ring.isEmpty()) {
            return null;
        }
        double minLat = 90;
        double minLon = 180;
        double maxLat = -90;
        double maxLon = -180;
        for (double[] point : ring) {
            minLat = Math.min(minLat, point[0]);
            maxLat = Math.max(maxLat, point[0]);
            minLon = Math.min(minLon, point[1]);
            maxLon = Math.max(maxLon, point[1]);
        }
        double pad = Math.max(bufferKm, 0d) / 111.32d;
        return new double[] {minLat - pad, minLon - pad, maxLat + pad, maxLon + pad};
    }

    static List<double[]> tiles(double[] box) {
        List<double[]> tiles = new ArrayList<>();
        for (double south = box[0]; south < box[2]; south += TILE_DEGREES) {
            double north = Math.min(box[2], south + TILE_DEGREES);
            for (double west = box[1]; west < box[3]; west += TILE_DEGREES) {
                double east = Math.min(box[3], west + TILE_DEGREES);
                tiles.add(new double[] {south, west, north, east});
            }
        }
        if (tiles.isEmpty()) {
            tiles.add(box);
        }
        return tiles;
    }

    private byte[] emptyPayload() {
        return "{\"elements\":[]}".getBytes(StandardCharsets.UTF_8);
    }

    private byte[] post(String query, int timeout) {
        URI uri = URI.create(overpassUrl);
        if (!hostAllowed(uri.getHost())) {
            throw new IllegalStateException("open data host is not allowed");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(Math.min(timeout, 5000));
            connection.setReadTimeout(timeout);
            connection.setRequestProperty("User-Agent", userAgent);
            connection.setRequestProperty(
                    "Content-Type", "application/x-www-form-urlencoded; charset=UTF-8");
            byte[] body =
                    ("data=" + URLEncoder.encode(query, StandardCharsets.UTF_8))
                            .getBytes(StandardCharsets.UTF_8);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
            }
            int status = connection.getResponseCode();
            if (status >= 400) {
                throw new IOException("open data host returned " + status);
            }
            try (InputStream input = connection.getInputStream()) {
                return readCapped(input);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: overpass", ex);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private boolean hostAllowed(String host) {
        if (host == null || host.isBlank()) {
            return false;
        }
        String liveHost = host();
        if (host.equalsIgnoreCase(liveHost)) {
            return true;
        }
        if (allowedHosts.isBlank()) {
            return false;
        }
        for (String allowed : allowedHosts.split(",")) {
            if (host.equalsIgnoreCase(allowed.trim())) {
                return true;
            }
        }
        return false;
    }

    private byte[] readCapped(InputStream input) throws IOException {
        byte[] buffer = new byte[8192];
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int read;
        while ((read = input.read(buffer)) >= 0) {
            if (out.size() + read > maxBytes) {
                throw new IOException("open data file exceeds max bytes");
            }
            out.write(buffer, 0, read);
        }
        return out.toByteArray();
    }
}
