package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import br.voy.domain.ports.OpenDataSourcePort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public abstract class FileOpenDataAdapter implements OpenDataSourcePort {

    private final PlaceSource source;
    private final String location;
    private final ObjectMapper objectMapper = new ObjectMapper();

    protected FileOpenDataAdapter(PlaceSource source, String location) {
        this.source = source;
        this.location = location;
    }

    @Override
    public PlaceSource source() {
        return source;
    }

    @Override
    public List<OpenPlaceRecord> readAll() {
        if (location == null || location.isBlank()) {
            return List.of();
        }
        try (InputStream input = open(location.trim())) {
            if (input == null) {
                return List.of();
            }
            JsonNode root = objectMapper.readTree(input);
            List<OpenPlaceRecord> records = new ArrayList<>();
            for (JsonNode node : root) {
                records.add(
                        OpenPlaceRecord.builder()
                                .externalId(node.path("externalId").asText())
                                .name(node.path("name").asText())
                                .latitude(node.path("latitude").asDouble())
                                .longitude(node.path("longitude").asDouble())
                                .category(node.path("category").asText())
                                .address(textOrNull(node.path("address")))
                                .source(source)
                                .build());
            }
            return records;
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: " + location, ex);
        }
    }

    private static InputStream open(String location) throws IOException {
        if (location.startsWith("classpath:")) {
            return FileOpenDataAdapter.class
                    .getClassLoader()
                    .getResourceAsStream(location.substring("classpath:".length()));
        }
        if (location.startsWith("http://") || location.startsWith("https://")) {
            return URI.create(location).toURL().openStream();
        }
        Path path = Path.of(location);
        if (!Files.exists(path)) {
            return null;
        }
        return Files.newInputStream(path);
    }

    private static String textOrNull(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String text = node.asText();
        return text == null || text.isBlank() ? null : text;
    }
}
