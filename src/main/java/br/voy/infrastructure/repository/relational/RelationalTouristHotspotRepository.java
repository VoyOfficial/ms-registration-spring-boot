package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.TouristHotspot;
import br.voy.domain.repository.TouristHotspotRepository;
import br.voy.infrastructure.model.TouristHotspotModel;
import br.voy.infrastructure.repository.jpa.TouristHotspotJpaRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalTouristHotspotRepository implements TouristHotspotRepository {

    private final TouristHotspotJpaRepository touristHotspotJpaRepository;

    public RelationalTouristHotspotRepository(
            TouristHotspotJpaRepository touristHotspotJpaRepository) {
        this.touristHotspotJpaRepository = touristHotspotJpaRepository;
    }

    @Override
    public List<TouristHotspot> findByDestinationId(Long destinationId) {
        List<TouristHotspot> hotspots = new ArrayList<>();
        if (destinationId == null) {
            return hotspots;
        }
        for (TouristHotspotModel model :
                touristHotspotJpaRepository.findByDestinationId(destinationId)) {
            hotspots.add(model.toDomain());
        }
        return hotspots;
    }

    @Override
    public List<TouristHotspot> findAll() {
        List<TouristHotspot> hotspots = new ArrayList<>();
        for (TouristHotspotModel model : touristHotspotJpaRepository.findAll()) {
            hotspots.add(model.toDomain());
        }
        return hotspots;
    }

    @Override
    public TouristHotspot save(TouristHotspot hotspot) {
        return touristHotspotJpaRepository.save(TouristHotspotModel.fromDomain(hotspot)).toDomain();
    }

    @Override
    public void deleteOsmDerivedByDestinationId(Long destinationId) {
        touristHotspotJpaRepository.deleteOsmDerivedByDestinationId(destinationId);
    }
}
