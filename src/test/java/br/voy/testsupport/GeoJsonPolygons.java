package br.voy.testsupport;

import br.voy.domain.entity.GeoPolygon;
import br.voy.infrastructure.repository.relational.JacksonGeoJsonPolygonAdapter;

public final class GeoJsonPolygons {

    private static final JacksonGeoJsonPolygonAdapter PARSER = new JacksonGeoJsonPolygonAdapter();

    private GeoJsonPolygons() {}

    public static GeoPolygon parse(String geoJson) {
        return PARSER.parse(geoJson);
    }
}
