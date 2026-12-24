package br.voy.domain.repository;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import java.util.List;
import java.util.Optional;

public interface PlaceSourceLinkRepository {

    PlaceSourceLink save(PlaceSourceLink link);

    Optional<PlaceSourceLink> findBySourceAndExternalId(PlaceSource source, String externalId);

    List<PlaceSourceLink> findByPlaceId(Long placeId);

    List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds);
}
