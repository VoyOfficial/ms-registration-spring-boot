package br.voy.infrastructure.repository.relational;

import br.voy.domain.entity.Curator;
import br.voy.domain.repository.CuratorRepository;
import br.voy.infrastructure.model.CuratorModel;
import br.voy.infrastructure.repository.jpa.CuratorJpaRepository;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
@Transactional
public class RelationalCuratorRepository implements CuratorRepository {

    @Autowired private JdbcTemplate jdbcTemplate;

    @Autowired private CuratorJpaRepository curatorJpaRepository;

    @Override
    @Transactional
    public void createActive(Long userId) {
        jdbcTemplate.update(
                "INSERT INTO registration.curator (user_id, active) VALUES (?, TRUE)", userId);
    }

    @Override
    public boolean isActive(Long userId) {
        Integer count =
                jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM registration.curator WHERE user_id = ? AND active = TRUE",
                        Integer.class,
                        userId);
        return count != null && count > 0;
    }

    @Override
    public Optional<Curator> findActiveByUserId(Long userId) {
        return curatorJpaRepository.findByUserIdAndActiveTrue(userId).map(CuratorModel::toDomain);
    }

    @Override
    public Optional<Curator> findByUserId(Long userId) {
        return curatorJpaRepository.findByUserId(userId).map(CuratorModel::toDomain);
    }

    @Override
    @Transactional
    public Curator save(Curator curator) {
        return curatorJpaRepository.save(CuratorModel.fromDomain(curator)).toDomain();
    }

    @Override
    public long countActive() {
        return curatorJpaRepository.countByActiveTrue();
    }
}
