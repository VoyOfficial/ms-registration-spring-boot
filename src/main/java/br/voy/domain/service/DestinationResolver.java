package br.voy.domain.service;

import br.voy.domain.entity.Destination;
import br.voy.domain.entity.GeoPolygon;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class DestinationResolver {

    public Destination resolve(double latitude, double longitude, List<Destination> destinations) {
        if (destinations == null) {
            return null;
        }
        for (Destination destination : destinations) {
            if (destination.getPolygonGeoJson() == null) {
                continue;
            }
            GeoPolygon polygon = GeoPolygon.parse(destination.getPolygonGeoJson());
            double buffer = destination.getBufferKm() == null ? 0d : destination.getBufferKm();
            if (polygon.contains(latitude, longitude, buffer)) {
                return destination;
            }
        }
        return null;
    }
}
