package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.PlaceSource;
import br.voy.domain.entity.PlaceSourceLink;
import br.voy.domain.repository.PlaceSourceLinkRepository;
import br.voy.infrastructure.model.PlaceSourceLinkModel;
import br.voy.infrastructure.repository.jpa.PlaceSourceLinkJpaRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalPlaceSourceLinkRepository implements PlaceSourceLinkRepository {

    @Autowired private PlaceSourceLinkJpaRepository placeSourceLinkJpaRepository;

    @Override
    public PlaceSourceLink save(PlaceSourceLink link) {
        return placeSourceLinkJpaRepository.save(PlaceSourceLinkModel.fromDomain(link)).toDomain();
    }

    @Override
    public Optional<PlaceSourceLink> findBySourceAndExternalId(
            PlaceSource source, String externalId) {
        return placeSourceLinkJpaRepository
                .findBySourceAndExternalId(source, externalId)
                .map(PlaceSourceLinkModel::toDomain);
    }

    @Override
    public List<PlaceSourceLink> findByPlaceId(Long placeId) {
        return map(placeSourceLinkJpaRepository.findByPlaceId(placeId));
    }

    @Override
    public List<PlaceSourceLink> findByPlaceIds(List<Long> placeIds) {
        if (placeIds == null || placeIds.isEmpty()) {
            return List.of();
        }
        return map(placeSourceLinkJpaRepository.findByPlaceIdIn(placeIds));
    }

    private static List<PlaceSourceLink> map(List<PlaceSourceLinkModel> models) {
        List<PlaceSourceLink> links = new ArrayList<>();
        for (PlaceSourceLinkModel model : models) {
            links.add(model.toDomain());
        }
        return links;
    }
}
