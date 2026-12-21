package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.ports.GeoJsonPolygonPort;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class JacksonGeoJsonPolygonAdapter implements GeoJsonPolygonPort {

    private static final ObjectMapper JSON = new ObjectMapper();

    @Override
    public GeoPolygon parse(String geoJson) {
        if (geoJson == null || geoJson.isBlank()) {
            return GeoPolygon.of(List.of());
        }
        try {
            JsonNode root = JSON.readTree(geoJson);
            JsonNode coordinates = root.path("coordinates");
            if (!coordinates.isArray() || coordinates.size() == 0) {
                return GeoPolygon.of(List.of());
            }
            JsonNode outer = coordinates.get(0);
            if (outer == null || !outer.isArray()) {
                return GeoPolygon.of(List.of());
            }
            List<double[]> ring = new ArrayList<>();
            for (JsonNode pair : outer) {
                if (pair == null || !pair.isArray() || pair.size() < 2) {
                    continue;
                }
                if (!pair.get(0).isNumber() || !pair.get(1).isNumber()) {
                    continue;
                }
                ring.add(new double[] {pair.get(1).asDouble(), pair.get(0).asDouble()});
            }
            if (ring.size() > 1) {
                double[] first = ring.get(0);
                double[] last = ring.get(ring.size() - 1);
                if (first[0] == last[0] && first[1] == last[1]) {
                    ring.remove(ring.size() - 1);
                }
            }
            return GeoPolygon.of(ring);
        } catch (Exception ex) {
            return GeoPolygon.of(List.of());
        }
    }
}
