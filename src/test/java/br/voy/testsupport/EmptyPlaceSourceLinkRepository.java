package br.voy.testsupport;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import java.util.List;
import java.util.Optional;

public class EmptyPlaceSourceLinkRepository implements PlaceSourceLinkRepository {

    @Override
    public PlaceSourceLink save(PlaceSourceLink link) {
        return link;
    }

    @Override
    public Optional<PlaceSourceLink> findBySourceAndExternalId(
            PlaceSource source, String externalId) {
        return Optional.empty();
    }

    @Override
    public List<PlaceSourceLink> findByPlaceId(Long placeId) {
        return List.of();
    }

    @Override
    public List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds) {
        return List.of();
    }
}
