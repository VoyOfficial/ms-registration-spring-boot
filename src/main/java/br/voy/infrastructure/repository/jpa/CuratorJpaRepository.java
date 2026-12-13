package br.voy.infrastructure.repository.jpa;

import br.voy.infrastructure.model.CuratorModel;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CuratorJpaRepository extends JpaRepository<CuratorModel, Long> {

    Optional<CuratorModel> findByUserIdAndActiveTrue(Long userId);

    Optional<CuratorModel> findByUserId(Long userId);

    long countByActiveTrue();
}
