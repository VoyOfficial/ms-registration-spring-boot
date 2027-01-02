package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.ports.OpenDataSourcePort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public abstract class FileOpenDataAdapter implements OpenDataSourcePort {

    private final PlaceSource source;
    private final String location;
    private final String allowedHosts;
    private final int maxBytes;
    private final ObjectMapper objectMapper = new ObjectMapper();

    protected FileOpenDataAdapter(PlaceSource source, String location) {
        this(source, location, "");
    }

    protected FileOpenDataAdapter(PlaceSource source, String location, String allowedHosts) {
        this(source, location, allowedHosts, 33554432);
    }

    protected FileOpenDataAdapter(
            PlaceSource source, String location, String allowedHosts, int maxBytes) {
        this.source = source;
        this.location = location;
        this.allowedHosts = allowedHosts == null ? "" : allowedHosts;
        this.maxBytes = maxBytes <= 0 ? 33554432 : maxBytes;
    }

    @Override
    public PlaceSource source() {
        return source;
    }

    @Override
    public List<OpenPlaceRecord> readAll() {
        byte[] payload = readBytes();
        if (payload.length == 0) {
            return List.of();
        }
        return parse(payload);
    }

    protected abstract List<OpenPlaceRecord> parse(byte[] payload);

    protected ObjectMapper mapper() {
        return objectMapper;
    }

    protected String location() {
        return location;
    }

    protected List<OpenPlaceRecord> parseSimplified(JsonNode root) {
        List<OpenPlaceRecord> records = new ArrayList<>();
        if (root == null || !root.isArray()) {
            return records;
        }
        for (JsonNode node : root) {
            if (!node.has("externalId")) {
                continue;
            }
            Double latitude = numericCoordinate(node.path("latitude"));
            Double longitude = numericCoordinate(node.path("longitude"));
            if (!usableCoordinates(latitude, longitude)) {
                continue;
            }
            records.add(
                    OpenPlaceRecord.builder()
                            .externalId(node.path("externalId").asText())
                            .name(node.path("name").asText())
                            .latitude(latitude)
                            .longitude(longitude)
                            .category(node.path("category").asText())
                            .address(textOrNull(node.path("address")))
                            .source(source)
                            .chain(node.path("chain").asBoolean(false) || hasChainHint(node))
                            .tripadvisorLocationId(
                                    firstText(
                                            node.path("tripadvisorLocationId"),
                                            node.path("tripadvisor")))
                            .build());
        }
        return records;
    }

    protected byte[] readBytes() {
        if (location == null || location.isBlank()) {
            return new byte[0];
        }
        try (InputStream input = open(location.trim())) {
            if (input == null) {
                return new byte[0];
            }
            return readCapped(input);
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: " + location, ex);
        }
    }

    protected int maxBytes() {
        return maxBytes;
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

    protected static String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asText();
        return text == null || text.isBlank() ? null : text;
    }

    protected static String firstText(JsonNode... nodes) {
        for (JsonNode node : nodes) {
            String text = textOrNull(node);
            if (text != null) {
                return text;
            }
        }
        return null;
    }

    protected static Double numericCoordinate(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull() || !node.isNumber()) {
            return null;
        }
        return node.asDouble();
    }

    protected static boolean usableCoordinates(double latitude, double longitude) {
        return usableCoordinates(Double.valueOf(latitude), Double.valueOf(longitude));
    }

    protected static boolean usableCoordinates(Double latitude, Double longitude) {
        if (latitude == null || longitude == null) {
            return false;
        }
        if (latitude == 0d && longitude == 0d) {
            return false;
        }
        return latitude >= -90d && latitude <= 90d && longitude >= -180d && longitude <= 180d;
    }

    private static boolean hasChainHint(JsonNode node) {
        return textOrNull(node.path("brand")) != null
                || textOrNull(node.path("brand:wikidata")) != null
                || (node.path("chains").isArray() && node.path("chains").size() > 0);
    }

    private InputStream open(String location) throws IOException {
        if (location.startsWith("classpath:")) {
            return FileOpenDataAdapter.class
                    .getClassLoader()
                    .getResourceAsStream(location.substring("classpath:".length()));
        }
        if (location.startsWith("http://") || location.startsWith("https://")) {
            return openRemote(URI.create(location));
        }
        Path path = Path.of(location);
        if (!Files.exists(path)) {
            return null;
        }
        return Files.newInputStream(path);
    }

    private InputStream openRemote(URI start) throws IOException {
        URI current = start;
        for (int hop = 0; hop < 5; hop++) {
            if (!hostAllowed(current.getHost())) {
                throw new IOException("open data host is not allowed");
            }
            HttpURLConnection connection = (HttpURLConnection) current.toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(10000);
            int status = connection.getResponseCode();
            if (status >= 300 && status < 400) {
                String location = connection.getHeaderField("Location");
                connection.disconnect();
                if (location == null || location.isBlank()) {
                    throw new IOException("open data redirect is missing");
                }
                current = current.resolve(location);
                continue;
            }
            if (status >= 400) {
                connection.disconnect();
                throw new IOException("open data host returned " + status);
            }
            return connection.getInputStream();
        }
        throw new IOException("open data redirect limit exceeded");
    }

    private boolean hostAllowed(String host) {
        if (host == null || host.isBlank() || allowedHosts.isBlank()) {
            return false;
        }
        for (String allowed : allowedHosts.split(",")) {
            if (host.equalsIgnoreCase(allowed.trim())) {
                return true;
            }
        }
        return false;
    }
}
