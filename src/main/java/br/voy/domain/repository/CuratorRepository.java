package br.voy.domain.repository;

import br.voy.domain.entity.Curator;
import java.util.Optional;

public interface CuratorRepository {

    Optional<Curator> findActiveByUserId(Long userId);

    Optional<Curator> findByUserId(Long userId);

    Curator save(Curator curator);

    long countActive();
}
