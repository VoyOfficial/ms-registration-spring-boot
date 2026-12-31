package br.voy.domain.ports;

import br.voy.domain.entity.GeoPolygon;
import br.voy.domain.entity.OpenPlaceRecord;
import br.voy.domain.entity.PlaceSource;
import java.util.ArrayList;
import java.util.List;

public interface OpenDataSourcePort {

    PlaceSource source();

    List<OpenPlaceRecord> readAll();

    default boolean readsPerDestination() {
        return false;
    }

    default List<OpenPlaceRecord> readWithin(GeoPolygon polygon, double bufferKm) {
        List<OpenPlaceRecord> inside = new ArrayList<>();
        for (OpenPlaceRecord record : readAll()) {
            if (polygon == null
                    || polygon.contains(record.getLatitude(), record.getLongitude(), bufferKm)) {
                inside.add(record);
            }
        }
        return inside;
    }
}
