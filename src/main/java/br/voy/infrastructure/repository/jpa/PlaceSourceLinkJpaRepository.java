package br.voy.infrastructure.repository.jpa;

import br.voy.domain.entity.PlaceSource;
import br.voy.infrastructure.model.PlaceSourceLinkModel;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlaceSourceLinkJpaRepository extends JpaRepository<PlaceSourceLinkModel, Long> {

    Optional<PlaceSourceLinkModel> findBySourceAndExternalId(PlaceSource source, String externalId);

    List<PlaceSourceLinkModel> findByPlaceId(Long placeId);

    List<PlaceSourceLinkModel> findByPlaceIdIn(Collection<Long> placeIds);
}
