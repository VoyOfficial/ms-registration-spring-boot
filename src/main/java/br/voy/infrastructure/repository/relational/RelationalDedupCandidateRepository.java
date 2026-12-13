package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.DedupCandidate;
import br.voy.domain.repository.DedupCandidateRepository;
import br.voy.infrastructure.model.DedupCandidateModel;
import br.voy.infrastructure.repository.jpa.DedupCandidateJpaRepository;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalDedupCandidateRepository implements DedupCandidateRepository {

    @Autowired private DedupCandidateJpaRepository dedupCandidateJpaRepository;

    @Override
    public DedupCandidate save(DedupCandidate candidate) {
        return dedupCandidateJpaRepository
                .save(DedupCandidateModel.fromDomain(candidate))
                .toDomain();
    }

    @Override
    public Optional<DedupCandidate> findById(Long id) {
        return dedupCandidateJpaRepository.findById(id).map(DedupCandidateModel::toDomain);
    }

    @Override
    public Optional<DedupCandidate> findByPair(long placeLowId, long placeHighId) {
        return dedupCandidateJpaRepository
                .findByPlaceLowIdAndPlaceHighId(placeLowId, placeHighId)
                .map(DedupCandidateModel::toDomain);
    }
}
