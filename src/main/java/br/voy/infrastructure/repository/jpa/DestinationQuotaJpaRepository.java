package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.DestinationQuotaModel;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DestinationQuotaJpaRepository extends JpaRepository<DestinationQuotaModel, Long> {

    Optional<DestinationQuotaModel> findByDestinationId(Long destinationId);
}
