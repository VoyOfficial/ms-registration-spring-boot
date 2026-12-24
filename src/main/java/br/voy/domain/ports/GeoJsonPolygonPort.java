package br.voy.domain.ports;

import br.voy.domain.entity.GeoPolygon;

public interface GeoJsonPolygonPort {

    GeoPolygon parse(String geoJson);
}
