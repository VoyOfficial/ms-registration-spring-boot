package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class FsqOsPlacesAdapter extends FileOpenDataAdapter {

    public FsqOsPlacesAdapter(String uri, String allowedHosts) {
        this(uri, allowedHosts, 33554432);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public FsqOsPlacesAdapter(
            @Value("${voy.opendata.fsq-os.uri:}") String uri,
            @Value("${voy.opendata.allowed-hosts:}") String allowedHosts,
            @Value("${voy.opendata.max-bytes:33554432}") int maxBytes) {
        super(PlaceSource.FSQ_OS, uri, allowedHosts, maxBytes);
    }

    @Override
    protected List<OpenPlaceRecord> parse(byte[] payload) {
        if (looksLikeParquet(payload)) {
            return FsqOsParquetConverter.parse(payload, location());
        }
        try {
            JsonNode root = mapper().readTree(payload);
            if (!root.isArray()) {
                return List.of();
            }
            if (root.size() > 0 && root.get(0).has("externalId")) {
                return parseSimplified(root);
            }
            return parseNative(root);
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: " + location(), ex);
        }
    }

    private List<OpenPlaceRecord> parseNative(JsonNode root) {
        List<OpenPlaceRecord> records = new ArrayList<>();
        for (JsonNode node : root) {
            String externalId = firstText(node.path("fsq_place_id"), node.path("fsq_id"));
            String name = textOrNull(node.path("name"));
            if (externalId == null || name == null) {
                continue;
            }
            Double latitude = numericCoordinate(node.path("latitude"));
            Double longitude = numericCoordinate(node.path("longitude"));
            if (!usableCoordinates(latitude, longitude)) {
                continue;
            }
            records.add(
                    OpenPlaceRecord.builder()
                            .externalId(externalId)
                            .name(name)
                            .latitude(latitude)
                            .longitude(longitude)
                            .category(fsqCategory(node))
                            .address(
                                    firstText(
                                            node.path("address"),
                                            node.path("location").path("address")))
                            .source(PlaceSource.FSQ_OS)
                            .chain(node.path("chains").isArray() && node.path("chains").size() > 0)
                            .tripadvisorLocationId(
                                    firstText(
                                            node.path("tripadvisor_id"),
                                            node.path("tripadvisorLocationId")))
                            .build());
        }
        return records;
    }

    private static String fsqCategory(JsonNode node) {
        JsonNode labels = node.path("fsq_category_labels");
        if (labels.isArray() && labels.size() > 0) {
            return labels.get(0).asText();
        }
        JsonNode categories = node.path("categories");
        if (categories.isArray() && categories.size() > 0) {
            JsonNode first = categories.get(0);
            String name = textOrNull(first.path("name"));
            return name == null ? first.asText() : name;
        }
        String category = textOrNull(node.path("category"));
        return category == null ? "" : category;
    }

    private static boolean looksLikeParquet(byte[] payload) {
        if (payload.length < 4) {
            return false;
        }
        String magic = new String(payload, 0, 4, StandardCharsets.US_ASCII);
        return "PAR1".equals(magic);
    }
}
