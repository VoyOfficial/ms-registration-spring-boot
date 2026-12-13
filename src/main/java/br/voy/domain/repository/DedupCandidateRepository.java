package br.voy.domain.repository;

import br.voy.domain.entity.DedupCandidate;
import java.util.Optional;

public interface DedupCandidateRepository {

    DedupCandidate save(DedupCandidate candidate);

    Optional<DedupCandidate> findById(Long id);
}
