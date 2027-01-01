package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OsmExtractAdapter extends FileOpenDataAdapter {

    private final boolean liveEnabled;
    private final OverpassOpenDataClient overpass;

    public OsmExtractAdapter(String uri, String allowedHosts) {
        this(uri, allowedHosts, false, null, 33554432);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public OsmExtractAdapter(
            @Value("${voy.opendata.osm.uri:}") String uri,
            @Value("${voy.opendata.allowed-hosts:}") String allowedHosts,
            @Value("${voy.opendata.live-enabled:true}") boolean liveEnabled,
            OverpassOpenDataClient overpass,
            @Value("${voy.opendata.max-bytes:33554432}") int maxBytes) {
        super(PlaceSource.OSM, uri, allowedHosts, maxBytes);
        this.liveEnabled = liveEnabled;
        this.overpass = overpass;
    }

    public boolean live() {
        return liveEnabled && (location() == null || location().isBlank());
    }

    @Override
    public boolean readsPerDestination() {
        return live();
    }

    @Override
    public List<OpenPlaceRecord> readAll() {
        if (live()) {
            return List.of();
        }
        return super.readAll();
    }

    @Override
    public List<OpenPlaceRecord> readWithin(
            br.voy.domain.entity.GeoPolygon polygon, double bufferKm) {
        if (!live()) {
            return super.readWithin(polygon, bufferKm);
        }
        if (overpass == null || polygon == null || polygon.ring().isEmpty()) {
            return List.of();
        }
        List<OpenPlaceRecord> records = new ArrayList<>();
        readWithinBatches(polygon, bufferKm, batch -> records.addAll(batch));
        return records;
    }

    @Override
    public boolean readWithinBatches(
            br.voy.domain.entity.GeoPolygon polygon,
            double bufferKm,
            java.util.function.Consumer<List<OpenPlaceRecord>> batches) {
        if (!live()) {
            return super.readWithinBatches(polygon, bufferKm, batches);
        }
        if (overpass == null || polygon == null || polygon.ring().isEmpty()) {
            return false;
        }
        return overpass.forEachPlacePayload(
                polygon, bufferKm, payload -> batches.accept(parse(payload)));
    }

    @Override
    protected List<OpenPlaceRecord> parse(byte[] payload) {
        if (looksLikePbf(payload)) {
            return OsmPbfConverter.parse(payload, location());
        }
        try {
            JsonNode root = mapper().readTree(payload);
            if (root.isArray()) {
                return parseSimplified(root);
            }
            if (root.has("elements")) {
                return parseOverpass(root.path("elements"));
            }
            if (root.has("features")) {
                return parseGeoJson(root.path("features"));
            }
            return List.of();
        } catch (IOException ex) {
            throw new IllegalStateException("open data file unreadable: " + location(), ex);
        }
    }

    private List<OpenPlaceRecord> parseOverpass(JsonNode elements) {
        List<OpenPlaceRecord> records = new ArrayList<>();
        for (JsonNode element : elements) {
            JsonNode tags = element.path("tags");
            String name = textOrNull(tags.path("name"));
            if (name == null) {
                continue;
            }
            double lat = element.path("lat").asDouble(Double.NaN);
            double lon = element.path("lon").asDouble(Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon)) {
                JsonNode center = element.path("center");
                lat = center.path("lat").asDouble(Double.NaN);
                lon = center.path("lon").asDouble(Double.NaN);
            }
            if (!usableCoordinates(lat, lon)) {
                continue;
            }
            String type = element.path("type").asText("node");
            String id = element.path("id").asText();
            records.add(
                    OpenPlaceRecord.builder()
                            .externalId(type + "/" + id)
                            .name(name)
                            .latitude(lat)
                            .longitude(lon)
                            .category(osmCategory(tags))
                            .address(osmAddress(tags))
                            .source(PlaceSource.OSM)
                            .chain(osmChain(tags))
                            .tripadvisorLocationId(osmTripadvisor(tags))
                            .build());
        }
        return records;
    }

    private List<OpenPlaceRecord> parseGeoJson(JsonNode features) {
        List<OpenPlaceRecord> records = new ArrayList<>();
        for (JsonNode feature : features) {
            JsonNode properties = feature.path("properties");
            JsonNode geometry = feature.path("geometry");
            String name = firstText(properties.path("name"), properties.path("name:en"));
            double[] point = geometryPoint(geometry);
            if (name == null || point == null) {
                continue;
            }
            String externalId =
                    firstText(feature.path("id"), properties.path("@id"), properties.path("id"));
            if (externalId == null) {
                continue;
            }
            records.add(
                    OpenPlaceRecord.builder()
                            .externalId(externalId)
                            .name(name)
                            .latitude(point[0])
                            .longitude(point[1])
                            .category(osmCategory(properties))
                            .address(osmAddress(properties))
                            .source(PlaceSource.OSM)
                            .chain(osmChain(properties))
                            .tripadvisorLocationId(osmTripadvisor(properties))
                            .build());
        }
        return records;
    }

    static String osmCategory(JsonNode tags) {
        return osmCategory(tagMap(tags));
    }

    static String osmCategory(Map<String, String> tags) {
        String tourism = blankToNull(tags.get("tourism"));
        if (tourism != null) {
            return tourism;
        }
        String amenity = blankToNull(tags.get("amenity"));
        if (amenity != null) {
            return amenity;
        }
        String shop = blankToNull(tags.get("shop"));
        return shop == null ? "" : shop;
    }

    static boolean osmChain(JsonNode tags) {
        return osmChain(tagMap(tags));
    }

    static boolean osmChain(Map<String, String> tags) {
        return blankToNull(tags.get("brand")) != null
                || blankToNull(tags.get("brand:wikidata")) != null;
    }

    static String osmTripadvisor(JsonNode tags) {
        return osmTripadvisor(tagMap(tags));
    }

    static String osmTripadvisor(Map<String, String> tags) {
        String ref = blankToNull(tags.get("ref:tripadvisor"));
        return ref != null ? ref : blankToNull(tags.get("tripadvisor"));
    }

    static String osmAddress(Map<String, String> tags) {
        String full = blankToNull(tags.get("addr:full"));
        return full != null ? full : blankToNull(tags.get("addr:street"));
    }

    private static String osmAddress(JsonNode tags) {
        return osmAddress(tagMap(tags));
    }

    private static Map<String, String> tagMap(JsonNode tags) {
        Map<String, String> mapped = new LinkedHashMap<>();
        if (tags == null || tags.isMissingNode() || tags.isNull()) {
            return mapped;
        }
        tags.fields()
                .forEachRemaining(
                        entry -> {
                            String value = textOrNull(entry.getValue());
                            if (value != null) {
                                mapped.put(entry.getKey(), value);
                            }
                        });
        return mapped;
    }

    private static double[] geometryPoint(JsonNode geometry) {
        if (geometry == null || geometry.isMissingNode()) {
            return null;
        }
        String type = geometry.path("type").asText("");
        JsonNode coordinates = geometry.path("coordinates");
        if ("Point".equals(type)) {
            if (!coordinates.isArray() || coordinates.size() < 2) {
                return null;
            }
            double lon = coordinates.get(0).asDouble(Double.NaN);
            double lat = coordinates.get(1).asDouble(Double.NaN);
            if (Double.isNaN(lat) || Double.isNaN(lon) || (lat == 0d && lon == 0d)) {
                return null;
            }
            return new double[] {lat, lon};
        }
        List<double[]> points = new ArrayList<>();
        collectPoints(coordinates, points);
        if (points.isEmpty()) {
            return null;
        }
        double lat = 0d;
        double lon = 0d;
        for (double[] point : points) {
            lat += point[0];
            lon += point[1];
        }
        lat /= points.size();
        lon /= points.size();
        if (lat == 0d && lon == 0d) {
            return null;
        }
        return new double[] {lat, lon};
    }

    private static void collectPoints(JsonNode node, List<double[]> points) {
        if (node == null || !node.isArray() || node.size() == 0) {
            return;
        }
        if (node.get(0).isNumber() && node.size() >= 2) {
            double lon = node.get(0).asDouble(Double.NaN);
            double lat = node.get(1).asDouble(Double.NaN);
            if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                points.add(new double[] {lat, lon});
            }
            return;
        }
        for (JsonNode child : node) {
            collectPoints(child, points);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static boolean looksLikePbf(byte[] payload) {
        if (payload.length < 4) {
            return false;
        }
        String head =
                new String(payload, 0, Math.min(payload.length, 64), StandardCharsets.ISO_8859_1);
        return head.contains("OSMHeader");
    }
}
