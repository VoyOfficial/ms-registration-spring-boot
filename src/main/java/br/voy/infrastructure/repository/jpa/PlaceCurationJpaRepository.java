package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.PlaceCurationModel;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PlaceCurationJpaRepository extends JpaRepository<PlaceCurationModel, Long> {

    Optional<PlaceCurationModel> findByPlaceIdAndCuratorId(Long placeId, Long curatorId);
}
