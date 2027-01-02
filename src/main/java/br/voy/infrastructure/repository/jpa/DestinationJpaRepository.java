package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.DestinationModel;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DestinationJpaRepository extends JpaRepository<DestinationModel, Long> {

    Optional<DestinationModel> findBySlug(String slug);

    int countBySlugStartingWithAndCreatedAtGreaterThanEqual(String prefix, LocalDateTime since);
}
