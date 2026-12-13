package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.DestinationPeakPeriodModel;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DestinationPeakPeriodJpaRepository
        extends JpaRepository<DestinationPeakPeriodModel, Long> {

    List<DestinationPeakPeriodModel> findByDestinationId(Long destinationId);
}
