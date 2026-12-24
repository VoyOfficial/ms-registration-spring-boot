package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.TripadvisorMappingModel;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripadvisorMappingJpaRepository
        extends JpaRepository<TripadvisorMappingModel, Long> {}
