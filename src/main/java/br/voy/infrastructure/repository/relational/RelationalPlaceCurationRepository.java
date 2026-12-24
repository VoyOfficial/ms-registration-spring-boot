package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.PlaceCuration;
import br.voy.domain.repository.PlaceCurationRepository;
import br.voy.infrastructure.model.PlaceCurationModel;
import br.voy.infrastructure.repository.jpa.PlaceCurationJpaRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalPlaceCurationRepository implements PlaceCurationRepository {

    @Autowired private PlaceCurationJpaRepository placeCurationJpaRepository;

    @Override
    public PlaceCuration save(PlaceCuration curation) {
        return placeCurationJpaRepository.save(PlaceCurationModel.fromDomain(curation)).toDomain();
    }

    @Override
    public Optional<PlaceCuration> findByPlaceIdAndCuratorId(Long placeId, Long curatorId) {
        return placeCurationJpaRepository
                .findByPlaceIdAndCuratorId(placeId, curatorId)
                .map(PlaceCurationModel::toDomain);
    }

    @Override
    public List<PlaceCuration> findByCuratorId(Long curatorId) {
        List<PlaceCuration> curations = new ArrayList<>();
        for (PlaceCurationModel model : placeCurationJpaRepository.findByCuratorId(curatorId)) {
            curations.add(model.toDomain());
        }
        return curations;
    }
}
