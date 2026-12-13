package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.DedupCandidateModel;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DedupCandidateJpaRepository extends JpaRepository<DedupCandidateModel, Long> {}
