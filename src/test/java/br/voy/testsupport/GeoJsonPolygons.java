package br.voy.testsupport;

import br.voy.domain.entity.GeoPolygon;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class GeoJsonPolygons {

    private static final Pattern NUMBER = Pattern.compile("-?\\d+(?:\\.\\d+)?");

    private GeoJsonPolygons() {}

    public static GeoPolygon parse(String geoJson) {
        if (geoJson == null || geoJson.isBlank()) {
            return GeoPolygon.of(List.of());
        }
        Matcher matcher = NUMBER.matcher(geoJson);
        List<Double> numbers = new ArrayList<>();
        while (matcher.find()) {
            numbers.add(Double.parseDouble(matcher.group()));
        }
        List<double[]> ring = new ArrayList<>();
        for (int index = 0; index + 1 < numbers.size(); index += 2) {
            ring.add(new double[] {numbers.get(index + 1), numbers.get(index)});
        }
        if (ring.size() > 1) {
            double[] first = ring.get(0);
            double[] last = ring.get(ring.size() - 1);
            if (first[0] == last[0] && first[1] == last[1]) {
                ring.remove(ring.size() - 1);
            }
        }
        return GeoPolygon.of(ring);
    }
}
