package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.DedupCandidateModel;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DedupCandidateJpaRepository extends JpaRepository<DedupCandidateModel, Long> {

    Optional<DedupCandidateModel> findByPlaceLowIdAndPlaceHighId(Long placeLowId, Long placeHighId);
}
