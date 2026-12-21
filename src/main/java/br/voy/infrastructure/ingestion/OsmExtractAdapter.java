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
public class OsmExtractAdapter extends FileOpenDataAdapter {

    public OsmExtractAdapter(@Value("${voy.opendata.osm.uri:}") String uri) {
        super(PlaceSource.OSM, uri);
    }

    @Override
    protected List<OpenPlaceRecord> parse(byte[] payload) {
        if (looksLikePbf(payload)) {
            throw new IllegalStateException(
                    "OSM PBF extracts must be converted to Overpass JSON or GeoJSON before ingest");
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
            if (Double.isNaN(lat) || Double.isNaN(lon)) {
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
            JsonNode coordinates = feature.path("geometry").path("coordinates");
            String name = firstText(properties.path("name"), properties.path("name:en"));
            if (name == null || !coordinates.isArray() || coordinates.size() < 2) {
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
                            .latitude(coordinates.get(1).asDouble())
                            .longitude(coordinates.get(0).asDouble())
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
        String tourism = textOrNull(tags.path("tourism"));
        if (tourism != null) {
            return tourism;
        }
        String amenity = textOrNull(tags.path("amenity"));
        if (amenity != null) {
            return amenity;
        }
        String shop = textOrNull(tags.path("shop"));
        return shop == null ? "" : shop;
    }

    static boolean osmChain(JsonNode tags) {
        return textOrNull(tags.path("brand")) != null
                || textOrNull(tags.path("brand:wikidata")) != null;
    }

    static String osmTripadvisor(JsonNode tags) {
        return firstText(tags.path("ref:tripadvisor"), tags.path("tripadvisor"));
    }

    private static String osmAddress(JsonNode tags) {
        String street = textOrNull(tags.path("addr:street"));
        String full = textOrNull(tags.path("addr:full"));
        return full != null ? full : street;
    }

    private static boolean looksLikePbf(byte[] payload) {
        if (payload.length < 4) {
            return false;
        }
        String head =
                new String(payload, 0, Math.min(payload.length, 16), StandardCharsets.ISO_8859_1);
        return head.contains("OSMHeader");
    }
}
