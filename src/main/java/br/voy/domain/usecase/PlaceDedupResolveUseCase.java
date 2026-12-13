package br.voy.domain.usecase;

import br.voy.domain.entity.DedupCandidate;

public interface PlaceDedupResolveUseCase {

    DedupCandidate resolve(Long candidateId, String decision, Long adminUserId);
}
