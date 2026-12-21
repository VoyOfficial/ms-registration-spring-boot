package br.voy.domain.repository;

import br.voy.domain.entity.TouristHotspot;
import java.util.List;

public interface TouristHotspotRepository {

    List<TouristHotspot> findAll();

    TouristHotspot save(TouristHotspot hotspot);

    void deleteOsmDerivedByDestinationId(Long destinationId);
}
