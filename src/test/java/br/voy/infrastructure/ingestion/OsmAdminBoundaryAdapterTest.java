package br.voy.infrastructure.ingestion;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.voy.domain.entity.GeoPolygon;
import br.voy.infrastructure.repository.relational.JacksonGeoJsonPolygonAdapter;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OsmAdminBoundaryAdapterTest {

    @Test
    @DisplayName("Out of order reversed outer ways stitch into a closed non-rectangular ring")
    void stitchesOutOfOrderReversedWays() throws Exception {
        String json =
                "{\"members\":["
                        + way("-23.50,-46.65", "-23.60,-46.70")
                        + ","
                        + way("-23.60,-46.60", "-23.50,-46.65")
                        + ","
                        + way("-23.60,-46.70", "-23.60,-46.60")
                        + "],\"bounds\":{\"minlat\":-23.60,\"minlon\":-46.70,\"maxlat\":-23.50,\"maxlon\":-46.60}}";
        List<double[]> ring = OsmAdminBoundaryAdapter.outerRing(new ObjectMapper().readTree(json));
        GeoPolygon polygon = new JacksonGeoJsonPolygonAdapter().parse(geoJson(ring));

        assertTrue(polygon.contains(-23.58, -46.65, 0));
        assertFalse(polygon.contains(-23.51, -46.69, 0));
        assertTrue(ring.size() >= 4);
        assertTrue(ring.size() < 6);
    }

    private static String way(String start, String end) {
        String[] a = start.split(",");
        String[] b = end.split(",");
        return "{\"role\":\"outer\",\"geometry\":[{\"lat\":"
                + a[0]
                + ",\"lon\":"
                + a[1]
                + "},{\"lat\":"
                + b[0]
                + ",\"lon\":"
                + b[1]
                + "}]}";
    }

    private static String geoJson(List<double[]> ring) {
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
