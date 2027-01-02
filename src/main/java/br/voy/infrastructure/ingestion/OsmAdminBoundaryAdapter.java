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

    private static final double EPS = 1e-7;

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

    static List<double[]> outerRing(JsonNode relation) {
        List<List<double[]>> ways = outerWays(relation);
        List<double[]> assembled = stitch(ways);
        if (closed(assembled)) {
            return assembled;
        }
        return boundsRing(relation);
    }

    private static List<List<double[]>> outerWays(JsonNode relation) {
        List<List<double[]>> ways = new ArrayList<>();
        JsonNode members = relation.path("members");
        if (!members.isArray()) {
            return ways;
        }
        for (JsonNode member : members) {
            String role = member.path("role").asText("");
            if (!"outer".equals(role) && !role.isBlank()) {
                continue;
            }
            JsonNode geometry = member.path("geometry");
            if (!geometry.isArray()) {
                continue;
            }
            List<double[]> way = new ArrayList<>();
            for (JsonNode point : geometry) {
                double lat = point.path("lat").asDouble(Double.NaN);
                double lon = point.path("lon").asDouble(Double.NaN);
                if (!Double.isNaN(lat) && !Double.isNaN(lon)) {
                    way.add(new double[] {lat, lon});
                }
            }
            if (way.size() >= 2) {
                ways.add(way);
            }
        }
        return ways;
    }

    private static List<double[]> stitch(List<List<double[]>> ways) {
        if (ways.isEmpty()) {
            return List.of();
        }
        List<List<double[]>> remaining = new ArrayList<>(ways);
        List<double[]> ring = new ArrayList<>(remaining.remove(0));
        while (!remaining.isEmpty()) {
            double[] end = ring.get(ring.size() - 1);
            int match = -1;
            boolean reverse = false;
            for (int i = 0; i < remaining.size(); i++) {
                List<double[]> way = remaining.get(i);
                if (same(end, way.get(0))) {
                    match = i;
                    reverse = false;
                    break;
                }
                if (same(end, way.get(way.size() - 1))) {
                    match = i;
                    reverse = true;
                    break;
                }
            }
            if (match < 0) {
                return List.of();
            }
            List<double[]> next = remaining.remove(match);
            if (reverse) {
                for (int i = next.size() - 2; i >= 0; i--) {
                    ring.add(next.get(i));
                }
            } else {
                for (int i = 1; i < next.size(); i++) {
                    ring.add(next.get(i));
                }
            }
        }
        return ring;
    }

    private static boolean closed(List<double[]> ring) {
        return ring.size() >= 4 && same(ring.get(0), ring.get(ring.size() - 1));
    }

    private static boolean same(double[] left, double[] right) {
        return Math.abs(left[0] - right[0]) <= EPS && Math.abs(left[1] - right[1]) <= EPS;
    }

    private static List<double[]> boundsRing(JsonNode relation) {
        List<double[]> ring = new ArrayList<>();
        if (!relation.has("bounds")) {
            return ring;
        }
        JsonNode bounds = relation.path("bounds");
        double minLat = bounds.path("minlat").asDouble(Double.NaN);
        double minLon = bounds.path("minlon").asDouble(Double.NaN);
        double maxLat = bounds.path("maxlat").asDouble(Double.NaN);
        double maxLon = bounds.path("maxlon").asDouble(Double.NaN);
        if (Double.isNaN(minLat)
                || Double.isNaN(minLon)
                || Double.isNaN(maxLat)
                || Double.isNaN(maxLon)) {
            return List.of();
        }
        ring.add(new double[] {minLat, minLon});
        ring.add(new double[] {minLat, maxLon});
        ring.add(new double[] {maxLat, maxLon});
        ring.add(new double[] {maxLat, minLon});
        ring.add(new double[] {minLat, minLon});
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
