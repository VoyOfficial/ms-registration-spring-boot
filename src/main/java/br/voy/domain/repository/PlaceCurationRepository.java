package br.voy.domain.repository;

import br.voy.domain.entity.PlaceCuration;
import java.util.Optional;

public interface PlaceCurationRepository {

    PlaceCuration save(PlaceCuration curation);

    Optional<PlaceCuration> findByPlaceIdAndCuratorId(Long placeId, Long curatorId);
}
