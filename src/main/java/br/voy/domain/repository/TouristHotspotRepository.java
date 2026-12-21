package br.voy.domain.repository;

import br.voy.domain.entity.TouristHotspot;
import java.util.List;

public interface TouristHotspotRepository {

    List<TouristHotspot> findAll();

    default List<TouristHotspot> findByDestinationId(Long destinationId) {
        List<TouristHotspot> matched = new java.util.ArrayList<>();
        for (TouristHotspot hotspot : findAll()) {
            if (destinationId != null && destinationId.equals(hotspot.getDestinationId())) {
                matched.add(hotspot);
            }
        }
        return matched;
    }

    TouristHotspot save(TouristHotspot hotspot);

    void deleteOsmDerivedByDestinationId(Long destinationId);
}
