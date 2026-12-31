package br.voy.infrastructure.ingestion;

import br.voy.domain.entity.MunicipalBoundary;
import br.voy.domain.ports.OsmAdminBoundaryPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OsmAdminBoundaryAdapter implements OsmAdminBoundaryPort {

    private final OverpassOpenDataClient overpass;
    private final int timeoutMs;
    private final ObjectMapper mapper = new ObjectMapper();

    public OsmAdminBoundaryAdapter(
            OverpassOpenDataClient overpass,
            @Value("${voy.opendata.boundary-timeout-ms:8000}") int timeoutMs) {
        this.overpass = overpass;
        this.timeoutMs = timeoutMs;
    }

    @Override
    public Optional<MunicipalBoundary> findMunicipality(double latitude, double longitude) {
        try {
            JsonNode root =
                    mapper.readTree(overpass.fetchMunicipality(latitude, longitude, timeoutMs));
            JsonNode elements = root.path("elements");
            if (!elements.isArray()) {
                return Optional.empty();
            }
            for (JsonNode element : elements) {
                if (!"relation".equals(element.path("type").asText())) {
                    continue;
                }
                String id = element.path("id").asText();
                String name = element.path("tags").path("name").asText("municipality");
                List<double[]> ring = outerRing(element);
                if (id == null || id.isBlank() || ring.size() < 3) {
                    continue;
                }
                return Optional.of(
                        MunicipalBoundary.builder()
                                .relationId(id)
                                .name(name)
                                .centroidLatitude(latitude)
                                .centroidLongitude(longitude)
                                .polygonGeoJson(toGeoJson(ring))
                                .build());
            }
            return Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private static List<double[]> outerRing(JsonNode relation) {
        List<double[]> ring = new ArrayList<>();
        JsonNode members = relation.path("members");
        if (members.isArray()) {
            for (JsonNode member : members) {
                if (!"outer".equals(member.path("role").asText())
                        && !member.path("role").asText("").isBlank()) {
                    continue;
                }
                JsonNode geometry = member.path("geometry");
                if (!geometry.isArray()) {
                    continue;
                }
                for (JsonNode point : geometry) {
                    double lat = point.path("lat").asDouble(Double.NaN);
                    double lon = point.path("lon").asDouble(Double.NaN);
                    if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                        ring.add(new double[] {lat, lon});
                    }
                }
            }
        }
        if (ring.size() < 3 && relation.has("bounds")) {
            JsonNode bounds = relation.path("bounds");
            double minLat = bounds.path("minlat").asDouble();
            double minLon = bounds.path("minlon").asDouble();
            double maxLat = bounds.path("maxlat").asDouble();
            double maxLon = bounds.path("maxlon").asDouble();
            ring.add(new double[] {minLat, minLon});
            ring.add(new double[] {minLat, maxLon});
            ring.add(new double[] {maxLat, maxLon});
            ring.add(new double[] {maxLat, minLon});
            ring.add(new double[] {minLat, minLon});
        }
        return ring;
    }

    private static String toGeoJson(List<double[]> ring) {
        StringBuilder json = new StringBuilder("{\"type\":\"Polygon\",\"coordinates\":[[");
        for (int i = 0; i < ring.size(); i++) {
            if (i > 0) {
                json.append(',');
            }
            json.append('[').append(ring.get(i)[1]).append(',').append(ring.get(i)[0]).append(']');
        }
        json.append("]]}");
        return json.toString();
    }
}
