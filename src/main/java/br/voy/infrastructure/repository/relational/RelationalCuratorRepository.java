package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.Curator;
import br.voy.domain.repository.CuratorRepository;
import br.voy.infrastructure.model.CuratorModel;
import br.voy.infrastructure.repository.jpa.CuratorJpaRepository;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalCuratorRepository implements CuratorRepository {

    @Autowired private CuratorJpaRepository curatorJpaRepository;

    @Override
    public Optional<Curator> findActiveByUserId(Long userId) {
        return curatorJpaRepository.findByUserIdAndActiveTrue(userId).map(CuratorModel::toDomain);
    }

    @Override
    public Optional<Curator> findByUserId(Long userId) {
        return curatorJpaRepository.findByUserId(userId).map(CuratorModel::toDomain);
    }

    @Override
    public Curator save(Curator curator) {
        return curatorJpaRepository.save(CuratorModel.fromDomain(curator)).toDomain();
    }

    @Override
    public long countActive() {
        return curatorJpaRepository.countByActiveTrue();
    }
}
